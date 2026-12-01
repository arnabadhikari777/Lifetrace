"""Historical GPS / session / place batch upload."""
from flask import request, jsonify, g

from app.api.v1 import api_v1_bp
from app.security.device_auth import require_device_auth
from app.services.sync_service import ingest_gps_batch
from app.models.travel_session import TravelSession
from app.models.visited_place import VisitedPlace
from app.utils.time_utils import parse_iso_datetime, utc_now
from app.extensions import db


@api_v1_bp.route("/sync/gps", methods=["POST"])
@require_device_auth
def sync_gps_batch():
    data = request.get_json(silent=True) or {}
    records = data.get("records")
    if not isinstance(records, list):
        return jsonify({"error": "invalid_payload", "message": "records must be a list"}), 400
    if len(records) == 0:
        return jsonify({"inserted": 0, "skipped": 0, "errors": [], "total_received": 0})
    result = ingest_gps_batch(g.device, records)
    return jsonify(result)


@api_v1_bp.route("/sync/sessions", methods=["POST"])
@require_device_auth
def sync_sessions():
    data = request.get_json(silent=True) or {}
    sessions = data.get("sessions") or []
    inserted = 0
    skipped = 0
    for item in sessions:
        sid = item.get("session_id")
        if not sid:
            continue
        if TravelSession.query.filter_by(session_id=sid).first():
            skipped += 1
            continue
        start = parse_iso_datetime(item.get("start_time"))
        if start is None:
            continue
        row = TravelSession(
            session_id=sid,
            device_id=g.device.id,
            start_latitude=item.get("start_latitude"),
            start_longitude=item.get("start_longitude"),
            end_latitude=item.get("end_latitude"),
            end_longitude=item.get("end_longitude"),
            start_time=start,
            end_time=parse_iso_datetime(item.get("end_time")),
            duration_seconds=item.get("duration_seconds"),
            distance_meters=item.get("distance_meters"),
            movement_type=item.get("movement_type"),
            point_count=item.get("point_count") or 0,
            is_complete=bool(item.get("is_complete")),
        )
        db.session.add(row)
        inserted += 1
    g.device.last_contact_at = utc_now()
    db.session.commit()
    return jsonify({"inserted": inserted, "skipped": skipped})


@api_v1_bp.route("/sync/places", methods=["POST"])
@require_device_auth
def sync_places():
    data = request.get_json(silent=True) or {}
    places = data.get("places") or []
    inserted = 0
    updated = 0
    for item in places:
        pid = item.get("place_id")
        if not pid:
            continue
        existing = VisitedPlace.query.filter_by(place_id=pid).first()
        if existing:
            existing.name = item.get("name") or existing.name
            existing.visit_count = item.get("visit_count") or existing.visit_count
            existing.total_duration_seconds = item.get("total_duration_seconds") or existing.total_duration_seconds
            existing.last_visit_at = parse_iso_datetime(item.get("last_visit_at")) or existing.last_visit_at
            existing.updated_at = utc_now()
            updated += 1
        else:
            try:
                lat = float(item["latitude"])
                lon = float(item["longitude"])
            except (KeyError, TypeError, ValueError):
                continue
            row = VisitedPlace(
                place_id=pid,
                device_id=g.device.id,
                name=item.get("name") or "Place",
                latitude=lat,
                longitude=lon,
                radius_meters=float(item.get("radius_meters") or 50),
                visit_count=int(item.get("visit_count") or 0),
                total_duration_seconds=int(item.get("total_duration_seconds") or 0),
                first_visit_at=parse_iso_datetime(item.get("first_visit_at")),
                last_visit_at=parse_iso_datetime(item.get("last_visit_at")),
            )
            db.session.add(row)
            inserted += 1
    g.device.last_contact_at = utc_now()
    db.session.commit()
    return jsonify({"inserted": inserted, "updated": updated})
