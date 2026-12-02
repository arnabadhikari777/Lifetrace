"""Visited places and individual place visits."""
from datetime import datetime, timezone

from app.extensions import db


class VisitedPlace(db.Model):
    __tablename__ = "visited_places"
    __table_args__ = (
        db.Index("ix_place_device", "device_id"),
    )

    id = db.Column(db.Integer, primary_key=True)
    place_id = db.Column(db.String(64), unique=True, nullable=False)
    device_id = db.Column(
        db.Integer, db.ForeignKey("devices.id", ondelete="CASCADE"), nullable=False
    )
    name = db.Column(db.String(128), nullable=False, default="Place")
    latitude = db.Column(db.Float, nullable=False)
    longitude = db.Column(db.Float, nullable=False)
    radius_meters = db.Column(db.Float, nullable=False, default=50.0)
    visit_count = db.Column(db.Integer, nullable=False, default=0)
    total_duration_seconds = db.Column(db.Integer, nullable=False, default=0)
    first_visit_at = db.Column(db.DateTime(timezone=True), nullable=True)
    last_visit_at = db.Column(db.DateTime(timezone=True), nullable=True)
    is_user_named = db.Column(db.Boolean, nullable=False, default=False)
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

    visits = db.relationship("PlaceVisit", back_populates="place", lazy="dynamic")

    def __repr__(self):
        return f"<VisitedPlace {self.name} ({self.place_id})>"


class PlaceVisit(db.Model):
    __tablename__ = "place_visits"
    __table_args__ = (
        db.Index("ix_visit_place_arrival", "place_id", "arrival_time"),
        db.Index("ix_visit_device", "device_id"),
    )

    id = db.Column(db.Integer, primary_key=True)
    visit_id = db.Column(db.String(64), unique=True, nullable=False)
    place_id = db.Column(
        db.Integer, db.ForeignKey("visited_places.id", ondelete="CASCADE"), nullable=False
    )
    device_id = db.Column(
        db.Integer, db.ForeignKey("devices.id", ondelete="CASCADE"), nullable=False
    )
    arrival_time = db.Column(db.DateTime(timezone=True), nullable=False)
    departure_time = db.Column(db.DateTime(timezone=True), nullable=True)
    last_seen_time = db.Column(db.DateTime(timezone=True), nullable=True)
    latitude = db.Column(db.Float, nullable=True)
    longitude = db.Column(db.Float, nullable=True)
    mean_accuracy = db.Column(db.Float, nullable=True)
    point_count = db.Column(db.Integer, nullable=True)
    duration_seconds = db.Column(db.Integer, nullable=True)
    confidence = db.Column(db.Float, nullable=True)
    is_complete = db.Column(db.Boolean, nullable=False, default=False)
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

    place = db.relationship("VisitedPlace", back_populates="visits")

    def __repr__(self):
        return f"<PlaceVisit {self.visit_id}>"
