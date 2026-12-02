"""Dashboard history/status API: secure access, day view, pagination, honest online/live state."""
from datetime import datetime, timedelta, timezone

from tests.conftest import gps, iso
from tests.test_sync import place, post, session, visit


def seed_day(client, device, base):
    post(client, device, "gps", "records", [gps(i, base=base) for i in range(40)])
    post(client, device, "places", "places", [place()])
    post(client, device, "visits", "visits", [visit(arrival_time=iso(base), departure_time=iso(base + timedelta(minutes=20)),
                                                    last_seen_time=iso(base + timedelta(minutes=20)))])
    post(client, device, "sessions", "sessions", [session(start_time=iso(base + timedelta(minutes=21)), end_time=iso(base + timedelta(minutes=41)))])


def test_day_view_returns_points_visits_sessions_in_order(client, owner, device):
    base = datetime(2026, 11, 20, 8, 0, tzinfo=timezone.utc)
    seed_day(client, device, base)
    j = owner.get(f"/dashboard/api/devices/{device['device_id']}/day?date=2026-11-20&tz=UTC").get_json()
    assert j["total_points"] == 40 and len(j["points"]) == 40
    times = [p["t"] for p in j["points"]]
    assert times == sorted(times)
    assert len(j["visits"]) == 1 and j["visits"][0]["place_name"] == "Home" and j["visits"][0]["duration_seconds"] == 1800
    assert j["sessions"][0]["movement_type"] == "vehicle"
    kinds = [t["kind"] for t in j["timeline"]]
    assert kinds == ["stationary", "vehicle"]
    assert j["summary"]["seconds_by_type"]["vehicle"] == 1200


def test_other_day_is_empty(owner, client, device):
    seed_day(client, device, datetime(2026, 11, 20, 8, 0, tzinfo=timezone.utc))
    j = owner.get(f"/dashboard/api/devices/{device['device_id']}/day?date=2026-11-21&tz=UTC").get_json()
    assert j["total_points"] == 0 and j["visits"] == [] and j["sessions"] == []


def test_timezone_changes_day_boundary_without_altering_timestamps(owner, client, device):
    # 20:00 UTC on 2026-11-20 is already 2026-11-21 01:30 in Asia/Kolkata (UTC+5:30)
    base = datetime(2026, 11, 20, 20, 0, tzinfo=timezone.utc)
    post(client, device, "gps", "records", [gps(0, base=base)])
    utc_day = owner.get(f"/dashboard/api/devices/{device['device_id']}/day?date=2026-11-20&tz=UTC").get_json()
    ist_day = owner.get(f"/dashboard/api/devices/{device['device_id']}/day?date=2026-11-21&tz=Asia/Kolkata").get_json()
    assert utc_day["total_points"] == 1 and ist_day["total_points"] == 1
    assert utc_day["points"][0]["t"] == ist_day["points"][0]["t"] == iso(base)      # stored UTC time unchanged


def test_invalid_tz_falls_back_and_invalid_date_rejected(owner, device):
    ok = owner.get(f"/dashboard/api/devices/{device['device_id']}/day?date=2026-11-20&tz=Not/AZone")
    assert ok.status_code == 200 and ok.get_json()["timezone"] == "UTC"
    assert owner.get(f"/dashboard/api/devices/{device['device_id']}/day?date=yesterday").status_code == 400


def test_unknown_device_404(owner):
    assert owner.get("/dashboard/api/devices/nope/day?date=2026-11-20").status_code == 404
    assert owner.get("/dashboard/api/devices/nope/points").status_code == 404


def test_large_day_is_downsampled_for_map_but_raw_is_paginated(app, client, owner, device):
    app.config["MAX_MAP_POINTS"] = 50
    base = datetime(2026, 11, 20, 0, 0, tzinfo=timezone.utc)
    for chunk in range(0, 300, 100):
        post(client, device, "gps", "records", [gps(i, base=base) for i in range(chunk, chunk + 100)])
    j = owner.get(f"/dashboard/api/devices/{device['device_id']}/day?date=2026-11-20&tz=UTC").get_json()
    assert j["total_points"] == 300 and j["points_returned"] == 50 and j["downsampled"] is True
    assert j["points"][0]["t"] == iso(base) and j["points"][-1]["t"] == iso(base + timedelta(seconds=10 * 299))
    page = owner.get(f"/dashboard/api/devices/{device['device_id']}/points?date=2026-11-20&tz=UTC&limit=120&offset=240").get_json()
    assert page["total"] == 300 and page["returned"] == 60 and page["has_more"] is False
    first = owner.get(f"/dashboard/api/devices/{device['device_id']}/points?date=2026-11-20&tz=UTC&limit=100").get_json()
    assert first["has_more"] is True and first["returned"] == 100


def test_points_limit_is_capped(owner, device):
    j = owner.get(f"/dashboard/api/devices/{device['device_id']}/points?limit=999999").get_json()
    assert j["limit"] == 5000


# ------------------------------------------------------------------ status honesty

def status(owner):
    return owner.get("/dashboard/api/status").get_json()["devices"][0]


def test_never_contacted_device_is_never_online(app, owner):
    from app.extensions import db
    from app.models.device import Device
    with app.app_context():
        db.session.add(Device(device_id="device-never-0001", device_name="Ghost"))
        db.session.commit()
    d = status(owner)
    assert d["contact_state"] == "never" and d["location"] is None and d["is_online"] is False


def _set_contact(app, minutes_ago):
    from app.extensions import db
    from app.models.device import Device
    from app.models.live_location import LiveLocation
    with app.app_context():
        when = datetime.now(timezone.utc) - timedelta(minutes=minutes_ago)
        dev = Device.query.one()
        dev.last_contact_at = when
        LiveLocation.query.one().server_received_at = when
        db.session.commit()


def test_recent_contact_is_online_and_live(app, client, owner, device):
    client.post("/api/v1/location/live", headers=device["headers"],
                json={"latitude": 22.5, "longitude": 88.3, "gps_timestamp": iso(datetime.now(timezone.utc)), "battery_percent": 70, "accuracy": 9})
    d = status(owner)
    assert d["contact_state"] == "online" and d["location"]["is_live"] is True
    assert d["location"]["label"] == "Live location" and d["location"]["battery_percent"] == 70


def test_old_location_is_labelled_last_known_not_live(app, client, owner, device):
    client.post("/api/v1/location/live", headers=device["headers"],
                json={"latitude": 22.5, "longitude": 88.3, "gps_timestamp": iso(datetime.now(timezone.utc))})
    _set_contact(app, 20)                       # between online (5 min) and offline (60 min) windows
    d = status(owner)
    assert d["contact_state"] == "stale" and d["location"]["is_live"] is False
    assert d["location"]["label"] == "Last known synchronized location"
    _set_contact(app, 600)
    d = status(owner)
    assert d["contact_state"] == "offline" and d["is_online"] is False and d["location"]["is_live"] is False


def test_tracking_status_is_reported_by_phone_and_marked_stale_when_old(app, client, owner, device):
    client.post("/api/v1/devices/heartbeat", headers=device["headers"], json={"tracking_status": "ACTIVE", "pending_records": 3})
    d = status(owner)
    assert d["tracking_status"] == "ACTIVE" and d["tracking_status_fresh"] is True and d["pending_records"] == 3
    from app.extensions import db
    from app.models.device import Device
    with app.app_context():
        Device.query.one().tracking_status_at = datetime.now(timezone.utc) - timedelta(hours=5)
        db.session.commit()
    assert status(owner)["tracking_status_fresh"] is False


def test_status_reports_sync_time_and_point_counts(client, owner, device):
    post(client, device, "gps", "records", [gps(i) for i in range(4)])
    d = status(owner)
    assert d["point_count"] == 4 and d["last_sync_at"] and d["first_point_at"] and d["last_point_at"]


# ------------------------------------------------------------------ page / device history API stays device-scoped

def test_dashboard_page_has_no_private_data_embedded(client, owner, device):
    post(client, device, "gps", "records", [gps(1, latitude=12.34567, longitude=76.54321)])
    html = owner.get("/").get_data(as_text=True)
    assert "12.3456" not in html and "76.5432" not in html
    assert 'name="csrf-token"' in html


def test_maps_key_comes_from_config_not_source(tmp_path):
    from tests.conftest import make_app, PASSWORD
    from app.extensions import db
    from app.models.dashboard_user import DashboardUser
    from app.security.password_hashing import hash_password
    from tests.test_dashboard_auth import login
    app = make_app(tmp_path, GOOGLE_MAPS_API_KEY="TESTKEY123")
    with app.app_context():
        db.session.add(DashboardUser(username="owner", password_hash=hash_password(PASSWORD)))
        db.session.commit()
    c = app.test_client()
    login(c)
    assert 'data-maps-key="TESTKEY123"' in c.get("/").get_data(as_text=True)


def test_device_history_api_only_returns_own_device_data(app, client, device):
    from tests.conftest import pair
    post(client, device, "gps", "records", [gps(1)])
    token2, _ = pair(app, "device-other-0002")
    j = client.get("/api/v1/history/gps", headers={"X-Device-Token": token2}).get_json()
    assert j["count"] == 0
    j = client.get("/api/v1/history/gps", headers=device["headers"]).get_json()
    assert j["count"] == 1
    assert client.get("/api/v1/history/gps?limit=abc", headers=device["headers"]).status_code == 400
