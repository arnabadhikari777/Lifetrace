"""Historical data retrieval (device-authenticated)."""
from flask import request, jsonify, g

from app.api.v1 import api_v1_bp
from app.security.device_auth import require_device_auth
from app.services.history_service import get_gps_records, get_visited_places, get_travel_sessions
from app.utils.time_utils import parse_iso_datetime, to_iso


@api_v1_bp.route("/history/gps", methods=["GET"])
@require_device_auth
def history_gps():
    start = parse_iso_datetime(request.args.get("start"))
    end = parse_iso_datetime(request.args.get("end"))
    try:
        limit = max(1, min(int(request.args.get("limit", 500)), 2000))
        offset = max(int(request.args.get("offset", 0)), 0)
    except ValueError:
        return jsonify({"error": "invalid_pagination"}), 400
    records = get_gps_records(g.device, start=start, end=end, limit=limit, offset=offset)
    return jsonify({
        "count": len(records),
        "records": [
            {
                "record_id": r.record_id,
                "latitude": r.latitude,
                "longitude": r.longitude,
                "accuracy": r.accuracy,
                "speed": r.speed,
                "altitude": r.altitude,
                "battery_percent": r.battery_percent,
                "gps_timestamp": to_iso(r.gps_timestamp),
                "server_received_at": to_iso(r.server_received_at),
            }
            for r in records
        ],
    })


@api_v1_bp.route("/history/places", methods=["GET"])
@require_device_auth
def history_places():
    places = get_visited_places(g.device)
    return jsonify({
        "places": [
            {
                "place_id": p.place_id,
                "name": p.name,
                "latitude": p.latitude,
                "longitude": p.longitude,
                "visit_count": p.visit_count,
                "total_duration_seconds": p.total_duration_seconds,
                "first_visit_at": to_iso(p.first_visit_at),
                "last_visit_at": to_iso(p.last_visit_at),
            }
            for p in places
        ]
    })


@api_v1_bp.route("/history/sessions", methods=["GET"])
@require_device_auth
def history_sessions():
    start = parse_iso_datetime(request.args.get("start"))
    end = parse_iso_datetime(request.args.get("end"))
    sessions = get_travel_sessions(g.device, start=start, end=end)
    return jsonify({
        "sessions": [
            {
                "session_id": s.session_id,
                "start_time": to_iso(s.start_time),
                "end_time": to_iso(s.end_time),
                "distance_meters": s.distance_meters,
                "movement_type": s.movement_type,
                "start_latitude": s.start_latitude,
                "start_longitude": s.start_longitude,
                "end_latitude": s.end_latitude,
                "end_longitude": s.end_longitude,
            }
            for s in sessions
        ]
    })
