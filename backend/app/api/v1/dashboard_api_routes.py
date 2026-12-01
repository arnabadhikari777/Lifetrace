"""JSON endpoints used by the web dashboard (session-authenticated)."""
from flask import jsonify, session, request

from app.api.v1 import api_v1_bp
from app.models.device import Device
from app.services.history_service import device_status_summary, get_gps_records, get_visited_places
from app.services.device_service import revoke_device_tokens
from app.utils.time_utils import parse_iso_datetime, to_iso
from app.security.dashboard_auth import login_required  # not used directly; check session


def _require_dashboard_session():
    if not session.get("dashboard_user_id"):
        return jsonify({"error": "unauthorized"}), 401
    return None


@api_v1_bp.route("/dashboard/status", methods=["GET"])
def dashboard_status():
    err = _require_dashboard_session()
    if err:
        return err
    devices = Device.query.order_by(Device.last_contact_at.desc().nullslast()).all()
    return jsonify({
        "devices": [device_status_summary(d) for d in devices]
    })


@api_v1_bp.route("/dashboard/devices/<device_id>/revoke", methods=["POST"])
def dashboard_revoke(device_id):
    err = _require_dashboard_session()
    if err:
        return err
    device = Device.query.filter_by(device_id=device_id).first()
    if not device:
        return jsonify({"error": "not_found"}), 404
    revoke_device_tokens(device)
    return jsonify({"status": "revoked", "device_id": device_id})


@api_v1_bp.route("/dashboard/devices/<device_id>/history", methods=["GET"])
def dashboard_history(device_id):
    err = _require_dashboard_session()
    if err:
        return err
    device = Device.query.filter_by(device_id=device_id).first()
    if not device:
        return jsonify({"error": "not_found"}), 404
    start = parse_iso_datetime(request.args.get("start"))
    end = parse_iso_datetime(request.args.get("end"))
    records = get_gps_records(device, start=start, end=end, limit=2000)
    return jsonify({
        "device_id": device_id,
        "count": len(records),
        "records": [
            {
                "latitude": r.latitude,
                "longitude": r.longitude,
                "gps_timestamp": to_iso(r.gps_timestamp),
                "accuracy": r.accuracy,
                "speed": r.speed,
            }
            for r in records
        ],
    })
