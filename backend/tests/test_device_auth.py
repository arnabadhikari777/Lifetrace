"""Device-token authentication and pairing."""
from tests.conftest import pair, iso, gps


def test_pairing_returns_token_once_and_stores_only_a_hash(app, device):
    from app.models.device_token import DeviceToken
    with app.app_context():
        rows = DeviceToken.query.all()
        assert len(rows) == 1
        assert rows[0].token_hash != device["token"]
        assert device["token"] not in rows[0].token_hash


def test_pairing_code_is_single_use(app):
    from app.services.device_service import create_pairing_code
    with app.app_context():
        code = create_pairing_code().code
    c = app.test_client()
    ok = c.post("/api/v1/devices/pair", json={"pairing_code": code, "device_id": "device-aaaa-0001"})
    again = c.post("/api/v1/devices/pair", json={"pairing_code": code, "device_id": "device-bbbb-0002"})
    assert ok.status_code == 201 and again.status_code == 400


def test_pairing_rejects_bad_code_and_short_id(app):
    c = app.test_client()
    assert c.post("/api/v1/devices/pair", json={"pairing_code": "NOPE", "device_id": "device-aaaa-0001"}).status_code == 400
    assert c.post("/api/v1/devices/pair", json={"pairing_code": "X", "device_id": "short"}).status_code == 400


def test_expired_pairing_code_rejected(app):
    from datetime import datetime, timedelta, timezone
    from app.extensions import db
    from app.services.device_service import create_pairing_code
    with app.app_context():
        row = create_pairing_code()
        row.expires_at = datetime.now(timezone.utc) - timedelta(minutes=1)
        db.session.commit()
        code = row.code
    r = app.test_client().post("/api/v1/devices/pair", json={"pairing_code": code, "device_id": "device-aaaa-0001"})
    assert r.status_code == 400


def test_endpoints_require_token(client):
    for method, path in [("post", "/api/v1/sync/gps"), ("post", "/api/v1/location/live"),
                         ("get", "/api/v1/history/gps"), ("post", "/api/v1/devices/heartbeat"),
                         ("post", "/api/v1/sync/places"), ("post", "/api/v1/sync/visits"),
                         ("post", "/api/v1/sync/sessions")]:
        r = getattr(client, method)(path, json={})
        assert r.status_code == 401, path


def test_wrong_token_rejected(client):
    assert client.post("/api/v1/sync/gps", json={"records": []}, headers={"X-Device-Token": "nope"}).status_code == 401


def test_bearer_header_also_accepted(client, device):
    r = client.post("/api/v1/devices/heartbeat", json={}, headers={"Authorization": "Bearer " + device["token"]})
    assert r.status_code == 200


def test_revoked_device_loses_access(app, owner, device):
    r = owner.post(f"/dashboard/api/devices/{device['device_id']}/revoke", headers={"X-CSRFToken": owner.csrf})
    assert r.status_code == 200
    assert app.test_client().post("/api/v1/devices/heartbeat", json={}, headers=device["headers"]).status_code in (401, 403)


def test_device_token_never_in_api_or_dashboard_output(app, owner, device):
    owner_status = owner.get("/dashboard/api/status").get_data(as_text=True)
    page = owner.get("/").get_data(as_text=True)
    assert device["token"] not in owner_status and device["token"] not in page
    assert "token" not in owner_status.lower()
    me = app.test_client().get("/api/v1/devices/me", headers=device["headers"]).get_data(as_text=True)
    assert device["token"] not in me


def test_device_cannot_read_dashboard_api(client, device):
    assert client.get("/dashboard/api/status", headers=device["headers"]).status_code == 401
