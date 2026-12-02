"""Live location endpoint (device-authenticated)."""
from flask import request, jsonify, g

from app.api.v1 import api_v1_bp
from app.security.device_auth import require_device_auth
from app.services.live_location_service import update_live_location
from app.utils.time_utils import to_iso
from app.utils.validation import ValidationError


@api_v1_bp.route("/location/live", methods=["POST"])
@require_device_auth
def post_live_location():
    data = request.get_json(silent=True)
    if not isinstance(data, dict):
        return jsonify({"error": "invalid_payload"}), 400
    try:
        loc = update_live_location(g.device, data)
    except ValidationError as e:
        return jsonify({"error": str(e)}), 400
    return jsonify({
        "status": "ok",
        "gps_timestamp": to_iso(loc.gps_timestamp),
        "server_received_at": to_iso(loc.server_received_at),
    })
