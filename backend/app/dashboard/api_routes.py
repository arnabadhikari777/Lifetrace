"""Session-authenticated JSON API used by the dashboard page.

Deliberately separate from /api/v1 (device-token API): device authentication is not weakened
and the browser endpoints keep CSRF protection (send the token in the X-CSRFToken header).
"""
from datetime import date

from flask import Blueprint, current_app, jsonify, request, session

from app.extensions import db, limiter
from app.models.device import Device
from app.security.dashboard_auth import api_login_required
from app.services.device_service import create_pairing_code, revoke_device_tokens
from app.services.history_service import (
    day_bounds_utc, day_history, device_status_summary, points_page, resolve_timezone,
)
from app.utils.time_utils import to_iso, utc_now
from app.utils.validation import optional_str

dashboard_api_bp = Blueprint("dashboard_api", __name__)


def _device_or_404(device_id: str):
    return Device.query.filter_by(device_id=device_id).first()


@dashboard_api_bp.route("/status", methods=["GET"])
@api_login_required
def status():
    devices = Device.query.order_by(Device.last_contact_at.desc()).all()
    return jsonify({"server_time": to_iso(utc_now()),
                    "devices": [device_status_summary(d) for d in devices]})


@dashboard_api_bp.route("/pairing-codes", methods=["POST"])
@api_login_required
@limiter.limit("30 per hour")
def pairing_code():
    data = request.get_json(silent=True) or {}
    try:
        minutes = max(1, min(int(data.get("minutes") or 15), 60))
    except (TypeError, ValueError):
        minutes = 15
    row = create_pairing_code(
        device_name_hint=optional_str(data.get("device_name_hint"), 128),
        created_by_user_id=session.get("dashboard_user_id"),
        minutes=minutes,
    )
    return jsonify({"code": row.code, "expires_at": to_iso(row.expires_at)}), 201


@dashboard_api_bp.route("/devices/<device_id>/revoke", methods=["POST"])
@api_login_required
def revoke(device_id):
    device = _device_or_404(device_id)
    if device is None:
        return jsonify({"error": "not_found"}), 404
    revoke_device_tokens(device)
    return jsonify({"status": "revoked", "device_id": device_id})


@dashboard_api_bp.route("/devices/<device_id>/day", methods=["GET"])
@api_login_required
def day(device_id):
    device = _device_or_404(device_id)
    if device is None:
        return jsonify({"error": "not_found"}), 404
    tz = resolve_timezone(request.args.get("tz"))
    raw = request.args.get("date")
    try:
        d = date.fromisoformat(raw) if raw else utc_now().astimezone(tz).date()
    except ValueError:
        return jsonify({"error": "invalid_date", "message": "Use YYYY-MM-DD"}), 400
    return jsonify(day_history(device, d, tz))


@dashboard_api_bp.route("/devices/<device_id>/points", methods=["GET"])
@api_login_required
def points(device_id):
    device = _device_or_404(device_id)
    if device is None:
        return jsonify({"error": "not_found"}), 404
    tz = resolve_timezone(request.args.get("tz"))
    try:
        limit = max(1, min(int(request.args.get("limit", 1000)), 5000))
        offset = max(int(request.args.get("offset", 0)), 0)
        start = end = None
        if request.args.get("date"):
            start, end = day_bounds_utc(date.fromisoformat(request.args["date"]), tz)
    except ValueError:
        return jsonify({"error": "invalid_parameters"}), 400
    return jsonify(points_page(device, start, end, limit, offset))
