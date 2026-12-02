"""Live ("last known") location + tracking-status reporting."""
from datetime import datetime

from app.extensions import db
from app.models.device import Device
from app.models.live_location import LiveLocation
from app.utils.time_utils import as_utc, utc_now
from app.utils.validation import (
    TRACKING_STATUSES, optional_float, optional_int, optional_str, parse_coordinates, parse_timestamp,
)


def apply_status_report(device: Device, tracking_status, pending_records) -> None:
    """Store what the PHONE reports about itself. The server never guesses these."""
    status = optional_str(tracking_status, 32)
    if status in TRACKING_STATUSES:
        device.tracking_status = status
        device.tracking_status_at = utc_now()
    pending = optional_int(pending_records, 0, 10**9)
    if pending is not None:
        device.pending_records = pending


def update_live_location(device: Device, data: dict) -> LiveLocation:
    """Raises ValidationError on bad coordinates/timestamp."""
    lat, lon = parse_coordinates(data.get("latitude"), data.get("longitude"))
    ts = parse_timestamp(data["gps_timestamp"], "timestamp") if data.get("gps_timestamp") else utc_now()
    now = utc_now()

    loc = LiveLocation.query.filter_by(device_id=device.id).first()
    if loc is None:
        loc = LiveLocation(device_id=device.id, latitude=lat, longitude=lon, gps_timestamp=ts)
        db.session.add(loc)
    # An out-of-order (older) push must not overwrite a newer last-known location.
    if loc.gps_timestamp is None or ts >= as_utc(loc.gps_timestamp):
        loc.latitude = lat
        loc.longitude = lon
        loc.accuracy = optional_float(data.get("accuracy"), 0, 1e6)
        loc.speed = optional_float(data.get("speed"), 0, 400)
        loc.altitude = optional_float(data.get("altitude"), -1000, 100000)
        loc.battery_percent = optional_int(data.get("battery_percent"), 0, 100)
        loc.gps_timestamp = ts
        loc.record_id = optional_str(data.get("record_id"), 64)
    loc.server_received_at = now
    loc.updated_at = now
    device.last_contact_at = now
    device.last_sync_at = now
    apply_status_report(device, data.get("tracking_status"), data.get("pending_records"))
    db.session.commit()
    return loc
