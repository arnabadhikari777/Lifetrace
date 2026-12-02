"""Device model – represents a registered Android device."""
from datetime import datetime, timezone

from app.extensions import db


class Device(db.Model):
    __tablename__ = "devices"

    id = db.Column(db.Integer, primary_key=True)
    device_id = db.Column(db.String(64), unique=True, nullable=False, index=True)
    device_name = db.Column(db.String(128), nullable=True)
    registered_at = db.Column(
        db.DateTime(timezone=True),
        nullable=False,
        default=lambda: datetime.now(timezone.utc),
    )
    last_contact_at = db.Column(db.DateTime(timezone=True), nullable=True)
    status = db.Column(db.String(32), nullable=False, default="active")  # active | revoked | disabled
    # Reported BY THE PHONE (never inferred by the server):
    tracking_status = db.Column(db.String(32), nullable=True)
    tracking_status_at = db.Column(db.DateTime(timezone=True), nullable=True)
    pending_records = db.Column(db.Integer, nullable=True)
    # Last time the server ACCEPTED synced data (history upload or live push) from the phone.
    last_sync_at = db.Column(db.DateTime(timezone=True), nullable=True)
    created_at = db.Column(
        db.DateTime(timezone=True),
        nullable=False,
        default=lambda: datetime.now(timezone.utc),
    )
    updated_at = db.Column(
        db.DateTime(timezone=True),
        nullable=False,
        default=lambda: datetime.now(timezone.utc),
        onupdate=lambda: datetime.now(timezone.utc),
    )

    tokens = db.relationship("DeviceToken", back_populates="device", lazy="dynamic")
    gps_records = db.relationship("GpsRecord", back_populates="device", lazy="dynamic")
    live_location = db.relationship(
        "LiveLocation", back_populates="device", uselist=False, lazy="joined"
    )

    def __repr__(self):
        return f"<Device {self.device_id}>"
