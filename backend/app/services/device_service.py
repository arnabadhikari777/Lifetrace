"""Device registration via one-time pairing codes and token management."""
import secrets
from datetime import datetime, timezone

from app.extensions import db
from app.models.device import Device
from app.models.device_token import DeviceToken
from app.models.pairing_code import PairingCode, generate_expiry
from app.security.device_auth import generate_device_token, hash_token
from app.utils.time_utils import utc_now


def create_pairing_code(device_name_hint: str | None = None, created_by_user_id: int | None = None, minutes: int = 15) -> PairingCode:
    """Dashboard-only: create a short-lived single-use pairing code."""
    code = secrets.token_hex(4).upper()  # 8 hex chars
    row = PairingCode(
        code=code,
        device_name_hint=device_name_hint,
        expires_at=generate_expiry(minutes),
        created_by_user_id=created_by_user_id,
    )
    db.session.add(row)
    db.session.commit()
    return row


def pair_device(pairing_code: str, device_id: str, device_name: str | None = None) -> tuple[Device, str]:
    """
    Consume a valid pairing code and issue a device token.
    Raises ValueError on invalid/expired/used code.
    """
    code = (pairing_code or "").strip().upper()
    if not code:
        raise ValueError("pairing_code_required")

    row = PairingCode.query.filter_by(code=code).first()
    if row is None or not row.is_valid():
        raise ValueError("invalid_or_expired_pairing_code")

    device = Device.query.filter_by(device_id=device_id).first()
    if device is None:
        device = Device(
            device_id=device_id,
            device_name=device_name or row.device_name_hint or "Android Device",
        )
        db.session.add(device)
        db.session.flush()
    else:
        if device.status != "active":
            device.status = "active"
        if device_name:
            device.device_name = device_name
        device.last_contact_at = utc_now()

    # Mark code used (single-use)
    row.is_used = True
    row.used_at = utc_now()

    # Issue a fresh token; revoke previous active tokens for this device
    DeviceToken.query.filter_by(device_id=device.id, is_revoked=False).update(
        {"is_revoked": True, "revoked_at": utc_now()}
    )
    raw_token = generate_device_token()
    token_row = DeviceToken(device_id=device.id, token_hash=hash_token(raw_token))
    db.session.add(token_row)
    db.session.commit()
    return device, raw_token


def revoke_device_tokens(device: Device) -> None:
    """Revoke every token and mark the device revoked (it can only come back via a new pairing code)."""
    DeviceToken.query.filter_by(device_id=device.id, is_revoked=False).update(
        {"is_revoked": True, "revoked_at": utc_now()}
    )
    device.status = "revoked"
    device.updated_at = utc_now()
    db.session.commit()


def heartbeat(device: Device, tracking_status=None, pending_records=None) -> None:
    from app.services.live_location_service import apply_status_report

    now = utc_now()
    device.last_contact_at = now
    device.last_sync_at = now
    apply_status_report(device, tracking_status, pending_records)
    db.session.commit()
