import os
import re
import sys
from datetime import datetime, timedelta, timezone

import pytest

sys.path.insert(0, os.path.dirname(os.path.dirname(__file__)))

from app import create_app  # noqa: E402
from app.extensions import db  # noqa: E402
from app.models.dashboard_user import DashboardUser  # noqa: E402
from app.security.password_hashing import hash_password  # noqa: E402
from flask_migrate import upgrade  # noqa: E402

MIGRATIONS = os.path.join(os.path.dirname(os.path.dirname(__file__)), "migrations")
SECRET = "s" * 48
PEPPER = "p" * 48
PASSWORD = "correct horse battery staple"


def make_app(tmp_path, **overrides):
    cfg = {
        "SECRET_KEY": SECRET, "DEVICE_TOKEN_PEPPER": PEPPER,
        "SQLALCHEMY_DATABASE_URI": f"sqlite:///{tmp_path}/test.db",
        "SESSION_COOKIE_SECURE": False, "RATELIMIT_ENABLED": False,
        "WTF_CSRF_ENABLED": True, "TESTING": True,
        "DASHBOARD_TIMEZONE": "UTC", "GOOGLE_MAPS_API_KEY": "",
    }
    cfg.update(overrides)
    app = create_app(env="testing", config_overrides=cfg)
    with app.app_context():
        upgrade(directory=MIGRATIONS)       # schema comes from the real migrations
    return app


@pytest.fixture()
def app(tmp_path):
    app = make_app(tmp_path)
    with app.app_context():
        db.session.add(DashboardUser(username="owner", password_hash=hash_password(PASSWORD)))
        db.session.commit()
    yield app
    with app.app_context():
        db.session.remove()
        db.engine.dispose()


@pytest.fixture()
def client(app):
    return app.test_client()


def csrf_token_from(html: str) -> str:
    m = re.search(r'name="csrf_token" value="([^"]+)"', html) or re.search(r'name="csrf-token" content="([^"]+)"', html)
    assert m, "no csrf token in page"
    return m.group(1)


@pytest.fixture()
def owner(app):
    """A browser client logged in as the dashboard owner, plus its CSRF token."""
    c = app.test_client()
    page = c.get("/login").get_data(as_text=True)
    resp = c.post("/login", data={"username": "owner", "password": PASSWORD, "csrf_token": csrf_token_from(page)})
    assert resp.status_code == 302
    c.csrf = csrf_token_from(c.get("/").get_data(as_text=True))
    return c


def pair(app, device_id="device-test-0001", name="Test Phone"):
    """Create a pairing code in the DB and exchange it for a device token (API path)."""
    from app.services.device_service import create_pairing_code
    c = app.test_client()
    with app.app_context():
        code = create_pairing_code().code
    r = c.post("/api/v1/devices/pair", json={"pairing_code": code, "device_id": device_id, "device_name": name})
    assert r.status_code == 201, r.get_json()
    return r.get_json()["token"], device_id


@pytest.fixture()
def device(app):
    token, device_id = pair(app)
    return {"token": token, "device_id": device_id, "headers": {"X-Device-Token": token}}


def iso(dt):
    return dt.astimezone(timezone.utc).isoformat().replace("+00:00", "Z")


def gps(i, base=None, lat=22.5726, lon=88.3639, **extra):
    base = base or (datetime.now(timezone.utc) - timedelta(hours=2))
    d = {"record_id": f"rec-{i}", "latitude": lat + i * 1e-5, "longitude": lon,
         "gps_timestamp": iso(base + timedelta(seconds=10 * i)), "accuracy": 8.0, "speed": 0.0}
    d.update(extra)
    return d
