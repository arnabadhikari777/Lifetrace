"""Live location endpoints."""
from flask import request, jsonify, g

from app.api.v1 import api_v1_bp
from app.security.device_auth import require_device_auth
from app.services.live_location_service import update_live_location
from app.utils.time_utils import to_iso


@api_v1_bp.route("/location/live", methods=["POST"])
@require_device_auth
def post_live_location():
    data = request.get_json(silent=True) or {}
    try:
        lat = float(data["latitude"])
        lon = float(data["longitude"])
    except (KeyError, TypeError, ValueError):
        return jsonify({"error": "invalid_coordinates"}), 400
    if not (-90 <= lat <= 90) or not (-180 <= lon <= 180):
        return jsonify({"error": "coordinates_out_of_range"}), 400

    loc = update_live_location(
        g.device,
        latitude=lat,
        longitude=lon,
        accuracy=data.get("accuracy"),
        speed=data.get("speed"),
        altitude=data.get("altitude"),
        battery_percent=data.get("battery_percent"),
        gps_timestamp=data.get("gps_timestamp"),
        record_id=data.get("record_id"),
    )
    return jsonify({
        "status": "ok",
        "gps_timestamp": to_iso(loc.gps_timestamp),
        "server_received_at": to_iso(loc.server_received_at),
    })
