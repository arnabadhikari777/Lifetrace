"""Latest known location for a device."""
from datetime import datetime, timezone

from app.extensions import db


class LiveLocation(db.Model):
    __tablename__ = "live_locations"

    id = db.Column(db.Integer, primary_key=True)
    device_id = db.Column(
        db.Integer, db.ForeignKey("devices.id", ondelete="CASCADE"), unique=True, nullable=False
    )
    latitude = db.Column(db.Float, nullable=False)
    longitude = db.Column(db.Float, nullable=False)
    accuracy = db.Column(db.Float, nullable=True)
    speed = db.Column(db.Float, nullable=True)
    altitude = db.Column(db.Float, nullable=True)
    battery_percent = db.Column(db.Integer, nullable=True)
    gps_timestamp = db.Column(db.DateTime(timezone=True), nullable=False)
    server_received_at = db.Column(
        db.DateTime(timezone=True),
        nullable=False,
        default=lambda: datetime.now(timezone.utc),
    )
    record_id = db.Column(db.String(64), nullable=True)
    updated_at = db.Column(
        db.DateTime(timezone=True),
        nullable=False,
        default=lambda: datetime.now(timezone.utc),
        onupdate=lambda: datetime.now(timezone.utc),
    )

    device = db.relationship("Device", back_populates="live_location")

    def __repr__(self):
        return f"<LiveLocation device={self.device_id} ({self.latitude},{self.longitude})>"
