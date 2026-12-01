"""History retrieval services for dashboard and AI context."""
from datetime import datetime, timedelta, timezone

from app.models.gps_record import GpsRecord
from app.models.travel_session import TravelSession
from app.models.visited_place import VisitedPlace, PlaceVisit
from app.models.live_location import LiveLocation
from app.models.device import Device
from app.utils.time_utils import to_iso


def get_gps_records(
    device: Device,
    start: datetime | None = None,
    end: datetime | None = None,
    limit: int = 1000,
    offset: int = 0,
) -> list[GpsRecord]:
    q = GpsRecord.query.filter_by(device_id=device.id)
    if start:
        q = q.filter(GpsRecord.gps_timestamp >= start)
    if end:
        q = q.filter(GpsRecord.gps_timestamp <= end)
    return q.order_by(GpsRecord.gps_timestamp.asc()).offset(offset).limit(limit).all()


def get_live_location(device: Device) -> LiveLocation | None:
    return LiveLocation.query.filter_by(device_id=device.id).first()


def get_visited_places(device: Device) -> list[VisitedPlace]:
    return VisitedPlace.query.filter_by(device_id=device.id).order_by(VisitedPlace.visit_count.desc()).all()


def get_travel_sessions(
    device: Device,
    start: datetime | None = None,
    end: datetime | None = None,
    limit: int = 100,
) -> list[TravelSession]:
    q = TravelSession.query.filter_by(device_id=device.id)
    if start:
        q = q.filter(TravelSession.start_time >= start)
    if end:
        q = q.filter(TravelSession.start_time <= end)
    return q.order_by(TravelSession.start_time.desc()).limit(limit).all()


def device_status_summary(device: Device) -> dict:
    loc = get_live_location(device)
    now = datetime.now(timezone.utc)
    last_contact = device.last_contact_at
    is_online = False
    if last_contact:
        delta = (now - last_contact).total_seconds()
        is_online = delta < 180  # 3 minutes

    return {
        "device_id": device.device_id,
        "device_name": device.device_name,
        "status": device.status,
        "is_online": is_online,
        "last_contact_at": to_iso(last_contact),
        "live_location": {
            "latitude": loc.latitude if loc else None,
            "longitude": loc.longitude if loc else None,
            "accuracy": loc.accuracy if loc else None,
            "speed": loc.speed if loc else None,
            "battery_percent": loc.battery_percent if loc else None,
            "gps_timestamp": to_iso(loc.gps_timestamp) if loc else None,
            "server_received_at": to_iso(loc.server_received_at) if loc else None,
        } if loc else None,
    }
