"""Historical batch upload (device-authenticated, idempotent).

Every response contains `accepted_ids`: the phone marks ONLY those records as synced.
"""
from flask import request, jsonify, g

from app.api.v1 import api_v1_bp
from app.security.device_auth import require_device_auth
from app.services import sync_service as svc


def _list_payload(key: str):
    data = request.get_json(silent=True)
    items = data.get(key) if isinstance(data, dict) else None
    if not isinstance(items, list):
        return None, (jsonify({"error": "invalid_payload", "message": f"{key} must be a list"}), 400)
    return items, None


def _handle(key: str, fn):
    items, err = _list_payload(key)
    if err:
        return err
    try:
        return jsonify(fn(g.device, items))
    except svc.BatchTooLarge as e:
        return jsonify({"error": "batch_too_large", "message": str(e)}), 413


@api_v1_bp.route("/sync/gps", methods=["POST"])
@require_device_auth
def sync_gps_batch():
    return _handle("records", svc.ingest_gps_batch)


@api_v1_bp.route("/sync/places", methods=["POST"])
@require_device_auth
def sync_places():
    return _handle("places", svc.upsert_places)


@api_v1_bp.route("/sync/visits", methods=["POST"])
@require_device_auth
def sync_visits():
    return _handle("visits", svc.upsert_visits)


@api_v1_bp.route("/sync/sessions", methods=["POST"])
@require_device_auth
def sync_sessions():
    return _handle("sessions", svc.upsert_sessions)
