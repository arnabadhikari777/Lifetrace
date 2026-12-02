"""GPS / place / visit / session upload: idempotency, validation, partial failure."""
from datetime import datetime, timedelta, timezone

from tests.conftest import gps, iso


def post(client, device, path, key, items):
    return client.post(f"/api/v1/sync/{path}", json={key: items}, headers=device["headers"])


def test_gps_batch_inserts_and_confirms_each_id(client, device):
    r = post(client, device, "gps", "records", [gps(i) for i in range(5)])
    j = r.get_json()
    assert r.status_code == 200 and j["inserted"] == 5 and j["errors"] == []
    assert sorted(j["accepted_ids"]) == [f"rec-{i}" for i in range(5)]


def test_duplicate_upload_is_idempotent_and_still_confirmed(client, app, device):
    batch = [gps(i) for i in range(3)]
    post(client, device, "gps", "records", batch)
    j = post(client, device, "gps", "records", batch).get_json()
    assert j["inserted"] == 0 and j["skipped"] == 3
    assert sorted(j["accepted_ids"]) == ["rec-0", "rec-1", "rec-2"]        # phone may mark them synced
    from app.models.gps_record import GpsRecord
    with app.app_context():
        assert GpsRecord.query.count() == 3


def test_duplicate_ids_inside_one_batch(client, app, device):
    j = post(client, device, "gps", "records", [gps(1), gps(1)]).get_json()
    assert j["inserted"] == 1 and j["skipped"] == 1


def test_partial_failure_confirms_only_valid_records(client, device):
    batch = [gps(0), gps(1, latitude=999), gps(2), gps(3, gps_timestamp="not-a-date"), gps(4)]
    j = post(client, device, "gps", "records", batch).get_json()
    assert sorted(j["accepted_ids"]) == ["rec-0", "rec-2", "rec-4"]
    errs = {e["id"]: e["error"] for e in j["errors"]}
    assert errs["rec-1"] == "coordinates_out_of_range"
    assert errs["rec-3"] == "invalid_timestamp"
    assert "rec-1" not in j["accepted_ids"] and "rec-3" not in j["accepted_ids"]


def test_invalid_coordinates_and_timestamps_rejected(client, device):
    bad = [gps(1, latitude="abc"), gps(2, longitude=181), gps(3, latitude=float("nan")),
           gps(4, gps_timestamp=iso(datetime.now(timezone.utc) + timedelta(days=30))),
           gps(5, gps_timestamp="1970-01-01T00:00:00Z"),
           {"latitude": 1, "longitude": 1, "gps_timestamp": iso(datetime.now(timezone.utc))},   # no id
           gps(6, record_id="bad id with spaces"), "not-an-object"]
    r = client.post("/api/v1/sync/gps", json={"records": bad}, headers=device["headers"])
    assert r.status_code == 200
    j = r.get_json()
    assert j["inserted"] == 0 and j["accepted_ids"] == [] and len(j["errors"]) == len(bad)


def test_optional_metadata_garbage_does_not_lose_the_location(client, app, device):
    j = post(client, device, "gps", "records", [gps(1, accuracy=-5, speed="fast", battery_percent=500, provider="x" * 100)]).get_json()
    assert j["accepted_ids"] == ["rec-1"]
    from app.models.gps_record import GpsRecord
    with app.app_context():
        r = GpsRecord.query.one()
        assert r.accuracy is None and r.speed is None and r.battery_percent is None and len(r.provider) == 32


def test_invalid_payload_shape(client, device):
    assert client.post("/api/v1/sync/gps", json={"records": "x"}, headers=device["headers"]).status_code == 400
    assert client.post("/api/v1/sync/gps", json=[1], headers=device["headers"]).status_code == 400
    assert client.post("/api/v1/sync/sessions", json={}, headers=device["headers"]).status_code == 400


def test_oversized_batch_rejected_not_silently_truncated(app, client, device):
    app.config["MAX_GPS_BATCH_SIZE"] = 3
    r = post(client, device, "gps", "records", [gps(i) for i in range(5)])
    assert r.status_code == 413
    from app.models.gps_record import GpsRecord
    with app.app_context():
        assert GpsRecord.query.count() == 0


def test_record_id_cannot_be_taken_over_by_another_device(app, client, device):
    from tests.conftest import pair
    post(client, device, "gps", "records", [gps(1)])
    token2, _ = pair(app, "device-other-0002")
    j = client.post("/api/v1/sync/gps", json={"records": [gps(1)]}, headers={"X-Device-Token": token2}).get_json()
    assert j["accepted_ids"] == [] and j["errors"][0]["error"] == "id_conflict"


def test_sync_updates_last_sync_and_contact(app, client, device):
    post(client, device, "gps", "records", [gps(1)])
    from app.models.device import Device
    with app.app_context():
        d = Device.query.one()
        assert d.last_sync_at is not None and d.last_contact_at is not None


# ------------------------------------------------------------------ places / visits / sessions

def place(pid="place-1", **kw):
    d = {"place_id": pid, "name": "Home", "latitude": 22.5, "longitude": 88.3, "visit_count": 1,
         "total_duration_seconds": 600}
    d.update(kw)
    return d


def visit(vid="visit-1", pid="place-1", **kw):
    t = datetime.now(timezone.utc) - timedelta(hours=3)
    d = {"visit_id": vid, "place_id": pid, "latitude": 22.5, "longitude": 88.3, "arrival_time": iso(t),
         "last_seen_time": iso(t + timedelta(minutes=30)), "departure_time": iso(t + timedelta(minutes=30)),
         "duration_seconds": 1800, "is_complete": True, "point_count": 12}
    d.update(kw)
    return d


def session(sid="sess-1", **kw):
    t = datetime.now(timezone.utc) - timedelta(hours=2)
    d = {"session_id": sid, "start_time": iso(t), "end_time": iso(t + timedelta(minutes=20)),
         "start_latitude": 22.5, "start_longitude": 88.3, "end_latitude": 22.6, "end_longitude": 88.4,
         "duration_seconds": 1200, "distance_meters": 5000, "movement_type": "vehicle", "point_count": 30,
         "is_complete": True}
    d.update(kw)
    return d


def test_place_upload_and_update(client, app, device):
    j = post(client, device, "places", "places", [place()]).get_json()
    assert j["inserted"] == 1 and j["accepted_ids"] == ["place-1"]
    j = post(client, device, "places", "places", [place(visit_count=5, name="Office")]).get_json()
    assert j["updated"] == 1
    from app.models.visited_place import VisitedPlace
    with app.app_context():
        p = VisitedPlace.query.one()
        assert p.visit_count == 5 and p.name == "Office"


def test_place_validation(client, device):
    j = post(client, device, "places", "places", [place(latitude=200), place("p2", name="ok"), {"name": "no id"}]).get_json()
    assert j["accepted_ids"] == ["p2"] and len(j["errors"]) == 2


def test_visit_requires_known_place_then_succeeds_after_place_sync(client, device):
    j = post(client, device, "visits", "visits", [visit()]).get_json()
    assert j["accepted_ids"] == [] and j["errors"][0]["error"] == "unknown_place"      # stays pending on the phone
    post(client, device, "places", "places", [place()])
    j = post(client, device, "visits", "visits", [visit()]).get_json()
    assert j["accepted_ids"] == ["visit-1"]


def test_visit_idempotent_and_stale_partial_does_not_regress_final(client, app, device):
    post(client, device, "places", "places", [place()])
    post(client, device, "visits", "visits", [visit()])
    post(client, device, "visits", "visits", [visit()])
    j = post(client, device, "visits", "visits", [visit(is_complete=False, departure_time=None)]).get_json()
    assert j["accepted_ids"] == ["visit-1"]
    from app.models.visited_place import PlaceVisit
    with app.app_context():
        assert PlaceVisit.query.count() == 1
        v = PlaceVisit.query.one()
        assert v.is_complete and v.departure_time is not None


def test_visit_departure_before_arrival_rejected(client, device):
    post(client, device, "places", "places", [place()])
    t = datetime.now(timezone.utc) - timedelta(hours=1)
    j = post(client, device, "visits", "visits", [visit(arrival_time=iso(t), departure_time=iso(t - timedelta(minutes=5)))]).get_json()
    assert j["errors"][0]["error"] == "departure_before_arrival"


def test_session_upload_update_and_validation(client, app, device):
    j = post(client, device, "sessions", "sessions", [session(is_complete=False, end_time=None)]).get_json()
    assert j["inserted"] == 1
    j = post(client, device, "sessions", "sessions", [session()]).get_json()
    assert j["updated"] == 1 and j["accepted_ids"] == ["sess-1"]
    j = post(client, device, "sessions", "sessions", [session("s2", movement_type="teleport"), session("s3", start_latitude=999)]).get_json()
    assert j["accepted_ids"] == ["s2"] and j["errors"][0]["id"] == "s3"
    from app.models.travel_session import TravelSession
    with app.app_context():
        assert TravelSession.query.filter_by(session_id="s2").one().movement_type == "unknown"
        assert TravelSession.query.filter_by(session_id="sess-1").one().is_complete


def test_session_end_before_start_rejected(client, device):
    t = datetime.now(timezone.utc) - timedelta(hours=1)
    j = post(client, device, "sessions", "sessions", [session(start_time=iso(t), end_time=iso(t - timedelta(minutes=1)))]).get_json()
    assert j["errors"][0]["error"] == "end_before_start"


# ------------------------------------------------------------------ live location

def test_live_location_and_status_report(client, app, device):
    now = datetime.now(timezone.utc)
    r = client.post("/api/v1/location/live", headers=device["headers"], json={
        "latitude": 22.5, "longitude": 88.3, "gps_timestamp": iso(now), "battery_percent": 80,
        "tracking_status": "ACTIVE", "pending_records": 12})
    assert r.status_code == 200
    from app.models.device import Device
    with app.app_context():
        d = Device.query.one()
        assert d.tracking_status == "ACTIVE" and d.pending_records == 12


def test_live_location_rejects_bad_input(client, device):
    for body in [{}, {"latitude": 95, "longitude": 1}, {"latitude": "x", "longitude": 1},
                 {"latitude": 1, "longitude": 1, "gps_timestamp": "garbage"}]:
        assert client.post("/api/v1/location/live", headers=device["headers"], json=body).status_code == 400


def test_older_live_push_does_not_overwrite_newer(client, app, device):
    now = datetime.now(timezone.utc)
    client.post("/api/v1/location/live", headers=device["headers"], json={"latitude": 10, "longitude": 10, "gps_timestamp": iso(now)})
    client.post("/api/v1/location/live", headers=device["headers"], json={"latitude": 20, "longitude": 20, "gps_timestamp": iso(now - timedelta(minutes=5))})
    from app.models.live_location import LiveLocation
    with app.app_context():
        assert LiveLocation.query.one().latitude == 10


def test_unknown_tracking_status_ignored(client, app, device):
    client.post("/api/v1/devices/heartbeat", headers=device["headers"], json={"tracking_status": "HACKED"})
    from app.models.device import Device
    with app.app_context():
        assert Device.query.one().tracking_status is None
