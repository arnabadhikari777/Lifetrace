"""GPS record model – permanent storage of every location point."""
from datetime import datetime, timezone

from app.extensions import db


class GpsRecord(db.Model):
    __tablename__ = "gps_records"
    __table_args__ = (
        db.UniqueConstraint("record_id", name="uq_gps_record_id"),
        db.Index("ix_gps_device_timestamp", "device_id", "gps_timestamp"),
        db.Index("ix_gps_timestamp", "gps_timestamp"),
    )

    id = db.Column(db.Integer, primary_key=True)
    record_id = db.Column(db.String(64), nullable=False)  # client-generated UUID
    device_id = db.Column(
        db.Integer, db.ForeignKey("devices.id", ondelete="CASCADE"), nullable=False, index=True
    )
    latitude = db.Column(db.Float, nullable=False)
    longitude = db.Column(db.Float, nullable=False)
    accuracy = db.Column(db.Float, nullable=True)
    speed = db.Column(db.Float, nullable=True)
    altitude = db.Column(db.Float, nullable=True)
    bearing = db.Column(db.Float, nullable=True)
    battery_percent = db.Column(db.Integer, nullable=True)
    provider = db.Column(db.String(32), nullable=True)
    gps_timestamp = db.Column(db.DateTime(timezone=True), nullable=False)
    server_received_at = db.Column(
        db.DateTime(timezone=True),
        nullable=False,
        default=lambda: datetime.now(timezone.utc),
    )
    created_at = db.Column(
        db.DateTime(timezone=True),
        nullable=False,
        default=lambda: datetime.now(timezone.utc),
    )

    device = db.relationship("Device", back_populates="gps_records")

    def __repr__(self):
        return f"<GpsRecord {self.record_id} ({self.latitude},{self.longitude})>"
