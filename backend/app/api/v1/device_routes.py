"""Device pairing and authenticated device endpoints."""
from flask import request, jsonify, g, session

from app.api.v1 import api_v1_bp
from app.services.device_service import pair_device, heartbeat, create_pairing_code, revoke_device_tokens
from app.security.device_auth import require_device_auth
from app.extensions import limiter
from app.models.device import Device


@api_v1_bp.route("/devices/pair", methods=["POST"])
@limiter.limit("20 per hour")
def pair():
    """
    Exchange a one-time pairing code (created by dashboard) for a device token.
    Body: { "pairing_code": "...", "device_id": "...", "device_name": "..." }
    """
    data = request.get_json(silent=True) or {}
    pairing_code = (data.get("pairing_code") or "").strip()
    device_id = (data.get("device_id") or "").strip()
    if not device_id or len(device_id) < 8:
        return jsonify({"error": "invalid_device_id", "message": "device_id is required (min 8 chars)"}), 400
    try:
        device, raw_token = pair_device(pairing_code, device_id, data.get("device_name"))
    except ValueError as e:
        return jsonify({"error": str(e), "message": "Pairing failed"}), 400
    return jsonify({
        "device_id": device.device_id,
        "device_name": device.device_name,
        "token": raw_token,
        "status": device.status,
    }), 201


@api_v1_bp.route("/devices/pairing-codes", methods=["POST"])
@limiter.limit("30 per hour")
def create_code():
    """
    Dashboard session required. Creates a short-lived single-use pairing code.
    """
    if not session.get("dashboard_user_id"):
        return jsonify({"error": "unauthorized"}), 401
    data = request.get_json(silent=True) or {}
    code_row = create_pairing_code(
        device_name_hint=data.get("device_name_hint"),
        created_by_user_id=session.get("dashboard_user_id"),
        minutes=int(data.get("minutes") or 15),
    )
    return jsonify({
        "code": code_row.code,
        "expires_at": code_row.expires_at.isoformat(),
    }), 201


@api_v1_bp.route("/devices/heartbeat", methods=["POST"])
@require_device_auth
def device_heartbeat():
    heartbeat(g.device)
    return jsonify({"status": "ok", "device_id": g.device.device_id})


@api_v1_bp.route("/devices/me", methods=["GET"])
@require_device_auth
def device_me():
    d = g.device
    return jsonify({
        "device_id": d.device_id,
        "device_name": d.device_name,
        "status": d.status,
        "registered_at": d.registered_at.isoformat() if d.registered_at else None,
        "last_contact_at": d.last_contact_at.isoformat() if d.last_contact_at else None,
    })
