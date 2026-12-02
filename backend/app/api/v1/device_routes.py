"""Device pairing and authenticated device endpoints."""
from flask import request, jsonify, g

from app.api.v1 import api_v1_bp
from app.extensions import limiter
from app.security.device_auth import require_device_auth
from app.services.device_service import heartbeat, pair_device
from app.utils.time_utils import to_iso
from app.utils.validation import optional_str


@api_v1_bp.route("/devices/pair", methods=["POST"])
@limiter.limit("10 per hour")
def pair():
    """
    Exchange a one-time pairing code (created in the dashboard) for a device token.
    Body: { "pairing_code": "...", "device_id": "...", "device_name": "..." }
    """
    data = request.get_json(silent=True) or {}
    pairing_code = str(data.get("pairing_code") or "").strip()
    device_id = str(data.get("device_id") or "").strip()
    if len(device_id) < 8 or len(device_id) > 64:
        return jsonify({"error": "invalid_device_id", "message": "device_id is required (8-64 chars)"}), 400
    try:
        device, raw_token = pair_device(pairing_code, device_id, optional_str(data.get("device_name"), 128))
    except ValueError as e:
        return jsonify({"error": str(e), "message": "Pairing failed"}), 400
    # The raw token is returned exactly once, here. It is stored only as an HMAC hash.
    return jsonify({
        "device_id": device.device_id, "device_name": device.device_name,
        "token": raw_token, "status": device.status,
    }), 201


@api_v1_bp.route("/devices/heartbeat", methods=["POST"])
@require_device_auth
def device_heartbeat():
    data = request.get_json(silent=True) or {}
    heartbeat(g.device, data.get("tracking_status"), data.get("pending_records"))
    return jsonify({"status": "ok", "device_id": g.device.device_id})


@api_v1_bp.route("/devices/me", methods=["GET"])
@require_device_auth
def device_me():
    d = g.device
    return jsonify({
        "device_id": d.device_id, "device_name": d.device_name, "status": d.status,
        "registered_at": to_iso(d.registered_at), "last_contact_at": to_iso(d.last_contact_at),
    })
