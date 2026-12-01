"""One-time device pairing codes (dashboard-authorized)."""
from datetime import datetime, timezone, timedelta

from app.extensions import db


class PairingCode(db.Model):
    __tablename__ = "pairing_codes"

    id = db.Column(db.Integer, primary_key=True)
    code = db.Column(db.String(12), unique=True, nullable=False, index=True)
    device_name_hint = db.Column(db.String(128), nullable=True)
    created_at = db.Column(
        db.DateTime(timezone=True),
        nullable=False,
        default=lambda: datetime.now(timezone.utc),
    )
    expires_at = db.Column(db.DateTime(timezone=True), nullable=False)
    used_at = db.Column(db.DateTime(timezone=True), nullable=True)
    is_used = db.Column(db.Boolean, nullable=False, default=False)
    created_by_user_id = db.Column(db.Integer, nullable=True)

    def is_valid(self) -> bool:
        now = datetime.now(timezone.utc)
        if self.is_used:
            return False
        exp = self.expires_at
        if exp.tzinfo is None:
            exp = exp.replace(tzinfo=timezone.utc)
        return now < exp


def generate_expiry(minutes: int = 15) -> datetime:
    return datetime.now(timezone.utc) + timedelta(minutes=minutes)
