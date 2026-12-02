"""Device token generation, hashing and validation."""
import hashlib
import hmac
import secrets
from datetime import datetime, timezone
from functools import wraps

from flask import request, jsonify, g, current_app

from app.extensions import db
from app.models.device import Device
from app.models.device_token import DeviceToken


def generate_device_token() -> str:
    """Generate a cryptographically secure opaque token."""
    return secrets.token_urlsafe(48)


def hash_token(raw_token: str, pepper: str | None = None) -> str:
    pepper = pepper or current_app.config.get("DEVICE_TOKEN_PEPPER", "")
    if not pepper:
        raise RuntimeError("DEVICE_TOKEN_PEPPER is not configured")
    return hmac.new(
        pepper.encode("utf-8"),
        raw_token.encode("utf-8"),
        hashlib.sha256,
    ).hexdigest()


def require_device_auth(f):
    """Decorator that validates the X-Device-Token header."""

    @wraps(f)
    def decorated(*args, **kwargs):
        raw = request.headers.get("X-Device-Token") or request.headers.get("Authorization", "")
        if raw.lower().startswith("bearer "):
            raw = raw[7:].strip()
        raw = raw.strip()
        if not raw:
            return jsonify({"error": "missing_device_token", "message": "Device token required"}), 401

        token_hash = hash_token(raw)
        token_row = DeviceToken.query.filter_by(token_hash=token_hash, is_revoked=False).first()
        if not token_row:
            return jsonify({"error": "invalid_device_token", "message": "Invalid or revoked token"}), 401

        device = db.session.get(Device, token_row.device_id)
        if not device or device.status != "active":
            return jsonify({"error": "device_inactive", "message": "Device is inactive or revoked"}), 403

        token_row.last_used_at = datetime.now(timezone.utc)
        device.last_contact_at = datetime.now(timezone.utc)
        db.session.commit()

        g.device = device
        g.device_token = token_row
        return f(*args, **kwargs)

    return decorated
