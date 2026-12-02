"""One-time /setup page: only while no owner exists, CSRF + rate limit + password rules."""
import pytest

from app.extensions import db
from app.models.dashboard_user import DashboardUser
from app.security.password_hashing import hash_password, verify_password
from tests.conftest import csrf_token_from, make_app

PW = "a-long-test-password"
TOKEN = "t" * 24


def users(app):
    with app.app_context():
        return DashboardUser.query.all()


def page_token(client, path="/setup"):
    return csrf_token_from(client.get(path).get_data(as_text=True))


def submit(client, token=None, **fields):
    data = {"username": "boss", "password": PW, "password_confirm": PW}
    data.update(fields)
    data["csrf_token"] = token or page_token(client)
    return client.post("/setup", data=data)


@pytest.fixture()
def fresh(tmp_path):
    return make_app(tmp_path)              # testing env, NO dashboard user yet


def test_setup_creates_hashed_owner_who_can_log_in(fresh):
    c = fresh.test_client()
    r = submit(c)
    assert r.status_code == 302 and r.headers["Location"].endswith("/login")
    (u,) = users(fresh)
    assert u.username == "boss" and u.password_hash.startswith("$argon2") and PW not in u.password_hash
    assert verify_password(u.password_hash, PW)
    page = c.get("/login").get_data(as_text=True)
    r = c.post("/login", data={"username": "boss", "password": PW, "csrf_token": csrf_token_from(page)})
    assert r.status_code == 302


def test_setup_is_one_time(fresh):
    c = fresh.test_client()
    tok = page_token(c)
    assert submit(c, token=tok).status_code == 302
    assert c.get("/setup").status_code == 404
    fresh_tok = page_token(c, "/login")                    # session was reset by setup: new CSRF token
    assert submit(c, token=fresh_tok, username="second").status_code == 404
    assert len(users(fresh)) == 1


def test_setup_404_when_owner_exists(client):                 # `client` fixture already has an owner
    assert client.get("/setup").status_code == 404
    tok = csrf_token_from(client.get("/login").get_data(as_text=True))
    assert client.post("/setup", data={"csrf_token": tok, "username": "x", "password": PW}).status_code == 404


def test_setup_404_when_owner_defined_by_env_hash(tmp_path):
    app = make_app(tmp_path, DASHBOARD_ADMIN_PASSWORD_HASH=hash_password(PW))
    assert app.test_client().get("/setup").status_code == 404


def test_setup_post_requires_csrf_token(fresh):
    c = fresh.test_client()
    assert c.post("/setup", data={"username": "boss", "password": PW}).status_code == 400
    c.get("/setup")
    assert c.post("/setup", data={"username": "boss", "password": PW, "csrf_token": "forged"}).status_code == 400
    assert users(fresh) == []


def test_setup_csrf_is_not_disabled(fresh):
    assert fresh.config["WTF_CSRF_ENABLED"] is True


@pytest.mark.parametrize("fields", [
    {"password": "short", "password_confirm": "short"},
    {"password": "x" * 300, "password_confirm": "x" * 300},
    {"password_confirm": "something-different-1"},
    {"username": ""},
    {"username": "bad name!"},
    {"username": "u" * 65},
])
def test_setup_rejects_bad_input(fresh, fields):
    r = submit(fresh.test_client(), **fields)
    assert r.status_code == 400 and users(fresh) == []


def test_setup_post_is_rate_limited(tmp_path):
    app = make_app(tmp_path, RATELIMIT_ENABLED=True)
    c = app.test_client()
    tok = page_token(c)
    codes = [submit(c, token=tok, password="short", password_confirm="short").status_code for _ in range(8)]
    assert 429 in codes and users(app) == []


# ---- production-like: setup needs SETUP_TOKEN --------------------------------------------
def test_production_setup_unavailable_without_token(tmp_path):
    app = make_app(tmp_path, APP_ENV="production")
    assert app.test_client().get("/setup").status_code == 404


def test_production_setup_ignores_too_short_token(tmp_path):
    app = make_app(tmp_path, APP_ENV="production", SETUP_TOKEN="short")
    assert app.test_client().get("/setup").status_code == 404


def test_production_setup_requires_correct_token(tmp_path):
    app = make_app(tmp_path, APP_ENV="production", SETUP_TOKEN=TOKEN)
    c = app.test_client()
    assert "setup_token" in c.get("/setup").get_data(as_text=True)
    assert submit(c, setup_token="wrong-token-wrong-token").status_code == 403
    assert submit(c).status_code == 403                                   # missing token
    assert users(app) == []
    r = submit(c, setup_token=TOKEN)
    assert r.status_code == 302 and len(users(app)) == 1
