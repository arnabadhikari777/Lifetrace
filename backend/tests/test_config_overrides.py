"""create_app() accepts dicts AND Flask-style config classes; production stays strict."""
import types

import pytest

from app import create_app
from app.config import ConfigError, load_overrides, resolve_env


@pytest.fixture(autouse=True)
def clean_env(monkeypatch):
    for k in ("FLASK_SECRET_KEY", "DEVICE_TOKEN_PEPPER", "APP_ENV", "FLASK_ENV", "DATABASE_URL"):
        monkeypatch.delenv(k, raising=False)


class Base:
    TESTING = True
    SECRET_KEY = "test-secret"
    SQLALCHEMY_DATABASE_URI = "sqlite:///:memory:"
    SESSION_COOKIE_SECURE = False
    lower_case = "ignored"
    _PRIVATE = "ignored"


class Child(Base):
    DASHBOARD_TIMEZONE = "Asia/Kolkata"


# ---- load_overrides ---------------------------------------------------------------------
def test_dict_and_none_behave_as_before():
    assert load_overrides(None) == {}
    d = {"SECRET_KEY": "x", "lower": 1}
    assert load_overrides(d) == d and load_overrides(d) is not d


def test_class_only_upper_case_attributes_incl_inherited():
    got = load_overrides(Child)
    assert got["TESTING"] is True and got["DASHBOARD_TIMEZONE"] == "Asia/Kolkata"
    assert got["SECRET_KEY"] == "test-secret"                       # inherited
    assert "lower_case" not in got and "_PRIVATE" not in got
    assert not any(k.startswith("__") for k in got)


def test_instance_and_namespace_objects():
    assert load_overrides(Base())["SECRET_KEY"] == "test-secret"
    assert load_overrides(types.SimpleNamespace(TESTING=True, nope=1)) == {"TESTING": True}


@pytest.mark.parametrize("bad", ["config.Class", b"x", 5, ["TESTING"], ("A",)])
def test_unsupported_types_are_rejected(bad):
    with pytest.raises(TypeError):
        load_overrides(bad)


# ---- create_app with a class ------------------------------------------------------------
def test_create_app_with_config_class():
    app = create_app(Child)
    assert app.config["SECRET_KEY"] == "test-secret"
    assert app.config["APP_ENV"] == "testing"
    assert app.config["DASHBOARD_TIMEZONE"] == "Asia/Kolkata"
    assert app.config["SESSION_COOKIE_SECURE"] is False


def test_create_app_with_dict_still_works():
    app = create_app({"SECRET_KEY": "s" * 48, "DEVICE_TOKEN_PEPPER": "p" * 48,
                      "SQLALCHEMY_DATABASE_URI": "sqlite:///:memory:", "TESTING": True})
    assert app.config["APP_ENV"] == "testing"


# ---- production stays strict -------------------------------------------------------------
class WeakNoTesting:
    SECRET_KEY = "short"
    SQLALCHEMY_DATABASE_URI = "sqlite:///:memory:"


def test_class_without_testing_flag_is_validated_as_production():
    with pytest.raises(ConfigError):
        create_app(WeakNoTesting)


def test_testing_false_is_validated_as_production():
    with pytest.raises(ConfigError):
        create_app({"TESTING": False, "SECRET_KEY": "short"})
    with pytest.raises(ConfigError):
        create_app({"TESTING": "yes", "SECRET_KEY": "short"})            # only the real boolean True counts


def test_explicit_env_argument_wins_over_testing_flag():
    with pytest.raises(ConfigError):
        create_app(Base, env="production")


@pytest.mark.parametrize("name", ["APP_ENV", "FLASK_ENV"])
@pytest.mark.parametrize("value", ["production", "staging", "bogus"])
def test_environment_saying_production_wins_over_testing_flag(monkeypatch, name, value):
    monkeypatch.setenv(name, value)
    assert resolve_env(None, {"TESTING": True}) == "production"
    with pytest.raises(ConfigError):
        create_app(Base)


def test_no_overrides_still_defaults_to_production():
    assert resolve_env() == "production"
    with pytest.raises(ConfigError):
        create_app()
