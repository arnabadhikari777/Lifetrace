"""Dashboard login, access control, CSRF, rate limiting."""
from tests.conftest import PASSWORD, csrf_token_from, make_app
from app.models.dashboard_user import DashboardUser
from app.extensions import db
from app.security.password_hashing import hash_password


def login(client, user="owner", password=PASSWORD, follow=False):
    page = client.get("/login").get_data(as_text=True)
    return client.post("/login", data={"username": user, "password": password, "csrf_token": csrf_token_from(page)},
                       follow_redirects=follow)


def test_login_page_renders_without_session(client):
    assert client.get("/login").status_code == 200


def test_login_success_and_wrong_password(client):
    assert login(client, password="wrong password").status_code == 200
    assert client.get("/").status_code == 302                        # still not logged in
    assert login(client).status_code == 302
    assert client.get("/").status_code == 200


def test_unknown_user_rejected(client):
    assert login(client, user="nobody").status_code == 200


def test_login_requires_csrf_token(client):
    r = client.post("/login", data={"username": "owner", "password": PASSWORD})
    assert r.status_code == 400


def test_pages_and_apis_require_login(client):
    assert client.get("/").status_code == 302
    assert "/login" in client.get("/").headers["Location"]
    for path in ["/dashboard/api/status", "/dashboard/api/devices/x/day", "/dashboard/api/devices/x/points"]:
        assert client.get(path).status_code == 401, path
    assert client.post("/dashboard/api/pairing-codes", json={}).status_code in (400, 401)


def test_logout_is_post_only_and_needs_csrf(owner):
    assert owner.get("/logout").status_code == 405
    assert owner.post("/logout").status_code == 400                   # no CSRF token
    r = owner.post("/logout", data={"csrf_token": owner.csrf})
    assert r.status_code == 302
    assert owner.get("/").status_code == 302


def test_no_public_setup_or_registration(client):
    assert client.get("/setup").status_code == 404
    assert client.get("/register").status_code == 404


def test_state_changing_dashboard_api_requires_csrf(owner):
    assert owner.post("/dashboard/api/pairing-codes", json={}).status_code == 400
    ok = owner.post("/dashboard/api/pairing-codes", json={}, headers={"X-CSRFToken": owner.csrf})
    assert ok.status_code == 201 and len(ok.get_json()["code"]) == 8


def test_open_redirect_is_blocked(client):
    page = client.get("/login?next=//evil.example/x").get_data(as_text=True)
    r = client.post("/login?next=//evil.example/x",
                    data={"username": "owner", "password": PASSWORD, "csrf_token": csrf_token_from(page)})
    assert r.status_code == 302 and "evil.example" not in r.headers["Location"]


def test_login_is_rate_limited(tmp_path):
    app = make_app(tmp_path, RATELIMIT_ENABLED=True)
    with app.app_context():
        db.session.add(DashboardUser(username="owner", password_hash=hash_password(PASSWORD)))
        db.session.commit()
    c = app.test_client()
    codes = [login(c, password="bad password").status_code for _ in range(12)]
    assert 429 in codes


def test_env_password_hash_creates_owner(tmp_path):
    h = hash_password(PASSWORD)
    app = make_app(tmp_path, DASHBOARD_ADMIN_PASSWORD_HASH=h, DASHBOARD_ADMIN_USERNAME="boss")
    c = app.test_client()
    assert login(c, user="boss").status_code == 302


def test_security_headers_present(client):
    r = client.get("/login")
    assert r.headers["X-Frame-Options"] == "DENY"
    assert "Content-Security-Policy" in r.headers
    assert r.headers["X-Content-Type-Options"] == "nosniff"
