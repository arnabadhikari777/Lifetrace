"""App factory and production-secret rules."""
import pytest

from app import create_app
from app.config import ConfigError

GOOD = {"FLASK_SECRET_KEY": "a" * 40, "DEVICE_TOKEN_PEPPER": "b" * 40}


def _clear(monkeypatch):
    for k in ("FLASK_SECRET_KEY", "DEVICE_TOKEN_PEPPER", "APP_ENV", "FLASK_ENV"):
        monkeypatch.delenv(k, raising=False)


def test_production_refuses_missing_secrets(monkeypatch):
    _clear(monkeypatch)
    with pytest.raises(ConfigError):
        create_app()          # production is the default


@pytest.mark.parametrize("bad", ["change-me", "dev-only-insecure-key", "short", "password"])
def test_production_refuses_placeholder_or_short_secret(monkeypatch, bad):
    _clear(monkeypatch)
    monkeypatch.setenv("FLASK_SECRET_KEY", bad)
    monkeypatch.setenv("DEVICE_TOKEN_PEPPER", "b" * 40)
    with pytest.raises(ConfigError):
        create_app()
    monkeypatch.setenv("FLASK_SECRET_KEY", "a" * 40)
    monkeypatch.setenv("DEVICE_TOKEN_PEPPER", bad)
    with pytest.raises(ConfigError):
        create_app()


def test_production_refuses_identical_secrets(monkeypatch):
    _clear(monkeypatch)
    monkeypatch.setenv("FLASK_SECRET_KEY", "z" * 40)
    monkeypatch.setenv("DEVICE_TOKEN_PEPPER", "z" * 40)
    with pytest.raises(ConfigError):
        create_app()


def test_production_starts_with_real_secrets(monkeypatch, tmp_path):
    _clear(monkeypatch)
    for k, v in GOOD.items():
        monkeypatch.setenv(k, v)
    monkeypatch.setenv("DATABASE_URL", f"sqlite:///{tmp_path}/x.db")
    app = create_app()
    assert app.config["SESSION_COOKIE_SECURE"] is True
    assert app.config["SECRET_KEY"] == "a" * 40


def test_development_uses_random_not_fixed_secrets(monkeypatch):
    _clear(monkeypatch)
    monkeypatch.setenv("APP_ENV", "development")
    a, b = create_app(), create_app()
    assert a.config["SECRET_KEY"] != b.config["SECRET_KEY"]
    assert a.config["SECRET_KEY"] not in ("change-me", "dev-only-insecure-key")


def test_no_create_all_in_factory():
    import inspect
    import app as pkg
    assert "create_all" not in inspect.getsource(pkg).replace("Do NOT call db.create_all()", "")
