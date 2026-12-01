"""Live location update service."""
from datetime import datetime, timezone

from app.extensions import db
from app.models.live_location import LiveLocation
from app.models.device import Device
from app.utils.time_utils import utc_now, parse_iso_datetime


def update_live_location(
    device: Device,
    *,
    latitude: float,
    longitude: float,
    accuracy: float | None = None,
    speed: float | None = None,
    altitude: float | None = None,
    battery_percent: int | None = None,
    gps_timestamp: str | datetime | None = None,
    record_id: str | None = None,
) -> LiveLocation:
    ts = parse_iso_datetime(gps_timestamp) if isinstance(gps_timestamp, str) else gps_timestamp
    if ts is None:
        ts = utc_now()

    loc = LiveLocation.query.filter_by(device_id=device.id).first()
    if loc is None:
        loc = LiveLocation(device_id=device.id)
        db.session.add(loc)

    loc.latitude = latitude
    loc.longitude = longitude
    loc.accuracy = accuracy
    loc.speed = speed
    loc.altitude = altitude
    loc.battery_percent = battery_percent
    loc.gps_timestamp = ts
    loc.server_received_at = utc_now()
    loc.record_id = record_id
    loc.updated_at = utc_now()

    device.last_contact_at = utc_now()
    db.session.commit()
    return loc
