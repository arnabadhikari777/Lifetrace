"""History retrieval and device-status computation (dashboard, AI context)."""
from datetime import date, datetime, time, timedelta, timezone
from math import asin, cos, radians, sin, sqrt
from zoneinfo import ZoneInfo, ZoneInfoNotFoundError

from flask import current_app
from sqlalchemy import func

from app.extensions import db
from app.models.device import Device
from app.models.gps_record import GpsRecord
from app.models.live_location import LiveLocation
from app.models.travel_session import TravelSession
from app.models.visited_place import PlaceVisit, VisitedPlace
from app.utils.time_utils import as_utc, to_iso, utc_now


# ------------------------------------------------------------------ basic queries (device API / AI)

def get_gps_records(device: Device, start=None, end=None, limit: int = 1000, offset: int = 0) -> list[GpsRecord]:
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


def get_travel_sessions(device: Device, start=None, end=None, limit: int = 100) -> list[TravelSession]:
    q = TravelSession.query.filter_by(device_id=device.id)
    if start:
        q = q.filter(TravelSession.start_time >= start)
    if end:
        q = q.filter(TravelSession.start_time <= end)
    return q.order_by(TravelSession.start_time.desc()).limit(limit).all()


# ------------------------------------------------------------------ device status

def contact_state(last_contact: datetime | None, now: datetime | None = None) -> str:
    """online / stale / offline / never - from REAL server-contact timestamps only."""
    if last_contact is None:
        return "never"
    now = now or utc_now()
    age = (now - as_utc(last_contact)).total_seconds()
    if age <= current_app.config["LIVE_LOCATION_STALE_SECONDS"]:
        return "online"
    if age <= current_app.config["DEVICE_OFFLINE_SECONDS"]:
        return "stale"
    return "offline"


def device_status_summary(device: Device, now: datetime | None = None) -> dict:
    """Never exposes tokens. Never claims 'live' for an old location."""
    now = now or utc_now()
    loc = get_live_location(device)
    state = contact_state(device.last_contact_at, now)
    online_window = current_app.config["LIVE_LOCATION_STALE_SECONDS"]

    location = None
    if loc is not None:
        received = as_utc(loc.server_received_at)
        age = (now - received).total_seconds() if received else None
        is_live = bool(state == "online" and age is not None and age <= online_window)
        location = {
            "latitude": loc.latitude, "longitude": loc.longitude,
            "accuracy": loc.accuracy, "speed": loc.speed, "battery_percent": loc.battery_percent,
            "gps_timestamp": to_iso(loc.gps_timestamp),
            "server_received_at": to_iso(loc.server_received_at),
            "age_seconds": int(age) if age is not None else None,
            "is_live": is_live,
            "label": "Live location" if is_live else "Last known synchronized location",
        }

    reported_at = as_utc(device.tracking_status_at)
    status_fresh = bool(reported_at and (now - reported_at).total_seconds() <= online_window * 2)

    point_count = db.session.query(func.count(GpsRecord.id)).filter(GpsRecord.device_id == device.id).scalar() or 0
    first_at = last_at = None
    if point_count:
        first_at, last_at = db.session.query(
            func.min(GpsRecord.gps_timestamp), func.max(GpsRecord.gps_timestamp)
        ).filter(GpsRecord.device_id == device.id).one()

    return {
        "device_id": device.device_id,
        "device_name": device.device_name,
        "status": device.status,
        "contact_state": state,
        "is_online": state == "online",
        "last_contact_at": to_iso(device.last_contact_at),
        "last_sync_at": to_iso(device.last_sync_at),
        "tracking_status": device.tracking_status,
        "tracking_status_at": to_iso(device.tracking_status_at),
        "tracking_status_fresh": status_fresh,
        "pending_records": device.pending_records,
        "location": location,
        "point_count": point_count,
        "first_point_at": to_iso(first_at),
        "last_point_at": to_iso(last_at),
    }


# ------------------------------------------------------------------ dashboard day view

def resolve_timezone(name: str | None) -> ZoneInfo | timezone:
    for candidate in (name, current_app.config.get("DASHBOARD_TIMEZONE"), "UTC"):
        if not candidate:
            continue
        try:
            return ZoneInfo(candidate)
        except (ZoneInfoNotFoundError, ValueError, OSError):
            continue
    return timezone.utc


def day_bounds_utc(day: date, tz) -> tuple[datetime, datetime]:
    """[start, end) of a calendar day in tz, as UTC. DST-safe (the day may be 23/25 h long)."""
    start = datetime.combine(day, time.min, tzinfo=tz)
    end = datetime.combine(day + timedelta(days=1), time.min, tzinfo=tz)
    return start.astimezone(timezone.utc), end.astimezone(timezone.utc)


def haversine_m(lat1, lon1, lat2, lon2) -> float:
    r = 6371000.0
    dlat, dlon = radians(lat2 - lat1), radians(lon2 - lon1)
    a = sin(dlat / 2) ** 2 + cos(radians(lat1)) * cos(radians(lat2)) * sin(dlon / 2) ** 2
    return 2 * r * asin(sqrt(a))


def _downsample(rows: list, max_points: int) -> tuple[list, bool]:
    if len(rows) <= max_points:
        return rows, False
    step = len(rows) / float(max_points - 1)
    picked = [rows[min(int(i * step), len(rows) - 1)] for i in range(max_points - 1)]
    picked.append(rows[-1])
    return picked, True


def day_history(device: Device, day: date, tz) -> dict:
    """Everything the owner needs to inspect one local day, in chronological order."""
    start, end = day_bounds_utc(day, tz)
    max_points = int(current_app.config["MAX_MAP_POINTS"])

    rows = (
        db.session.query(
            GpsRecord.latitude, GpsRecord.longitude, GpsRecord.gps_timestamp,
            GpsRecord.accuracy, GpsRecord.speed,
        )
        .filter(GpsRecord.device_id == device.id, GpsRecord.gps_timestamp >= start, GpsRecord.gps_timestamp < end)
        .order_by(GpsRecord.gps_timestamp.asc())
        .all()
    )
    total_points = len(rows)
    shown, downsampled = _downsample(rows, max_points)
    points = [
        {"lat": r.latitude, "lon": r.longitude, "t": to_iso(r.gps_timestamp), "acc": r.accuracy, "spd": r.speed}
        for r in shown
    ]

    visit_rows = (
        db.session.query(PlaceVisit, VisitedPlace)
        .join(VisitedPlace, PlaceVisit.place_id == VisitedPlace.id)
        .filter(
            PlaceVisit.device_id == device.id,
            PlaceVisit.arrival_time < end,
            func.coalesce(PlaceVisit.departure_time, PlaceVisit.last_seen_time, PlaceVisit.arrival_time) >= start,
        )
        .order_by(PlaceVisit.arrival_time.asc())
        .all()
    )
    visits = []
    for v, p in visit_rows:
        lat = v.latitude if v.latitude is not None else p.latitude
        lon = v.longitude if v.longitude is not None else p.longitude
        arrival, departure = as_utc(v.arrival_time), as_utc(v.departure_time)
        seen = as_utc(v.last_seen_time)
        shown_end = departure or seen
        duration = v.duration_seconds
        if duration is None and shown_end:
            duration = int((shown_end - arrival).total_seconds())
        visits.append({
            "visit_id": v.visit_id, "place_name": p.name, "latitude": lat, "longitude": lon,
            "arrival_time": to_iso(arrival), "departure_time": to_iso(departure),
            "last_seen_time": to_iso(seen), "duration_seconds": duration,
            "is_complete": v.is_complete, "ongoing": not v.is_complete,
            "mean_accuracy": v.mean_accuracy,
        })

    sessions = []
    for s in (
        TravelSession.query.filter(
            TravelSession.device_id == device.id,
            TravelSession.start_time < end,
            func.coalesce(TravelSession.end_time, TravelSession.start_time) >= start,
        ).order_by(TravelSession.start_time.asc()).all()
    ):
        sessions.append({
            "session_id": s.session_id, "movement_type": s.movement_type or "unknown",
            "start_time": to_iso(s.start_time), "end_time": to_iso(s.end_time),
            "duration_seconds": s.duration_seconds, "distance_meters": s.distance_meters,
            "start_latitude": s.start_latitude, "start_longitude": s.start_longitude,
            "end_latitude": s.end_latitude, "end_longitude": s.end_longitude,
            "point_count": s.point_count, "is_complete": s.is_complete,
        })

    timeline = [{"kind": "stationary", "start": v["arrival_time"], "end": v["departure_time"] or v["last_seen_time"],
                 "label": f"Stayed at {v['place_name']}", "duration_seconds": v["duration_seconds"],
                 "ongoing": v["ongoing"]} for v in visits]
    timeline += [{"kind": s["movement_type"], "start": s["start_time"], "end": s["end_time"],
                  "label": {"walking": "Walking", "vehicle": "Vehicle travel", "mixed": "Walking + vehicle"}
                  .get(s["movement_type"], "Movement (type unknown)"),
                  "duration_seconds": s["duration_seconds"], "distance_meters": s["distance_meters"],
                  "ongoing": not s["is_complete"]} for s in sessions]
    timeline.sort(key=lambda x: x["start"])

    totals = {"stationary": 0, "walking": 0, "vehicle": 0, "mixed": 0, "unknown": 0}
    for v in visits:
        totals["stationary"] += v["duration_seconds"] or 0
    for s in sessions:
        totals[s["movement_type"] if s["movement_type"] in totals else "unknown"] += s["duration_seconds"] or 0

    return {
        "date": day.isoformat(),
        "timezone": getattr(tz, "key", "UTC"),
        "range_utc": {"start": to_iso(start), "end": to_iso(end)},
        "total_points": total_points,
        "points_returned": len(points),
        "downsampled": downsampled,
        "points": points,
        "visits": visits,
        "sessions": sessions,
        "timeline": timeline,
        "summary": {
            "visit_count": len(visits), "session_count": len(sessions),
            "distance_meters": sum(s["distance_meters"] or 0 for s in sessions),
            "seconds_by_type": totals,
        },
        "note": ("Only data the phone had synchronized before it went offline is available. "
                 "Gaps mean the phone had not uploaded those periods (yet)."),
    }


def points_page(device: Device, start, end, limit: int, offset: int) -> dict:
    q = db.session.query(GpsRecord).filter(GpsRecord.device_id == device.id)
    if start:
        q = q.filter(GpsRecord.gps_timestamp >= start)
    if end:
        q = q.filter(GpsRecord.gps_timestamp < end)
    total = q.count()
    rows = q.order_by(GpsRecord.gps_timestamp.asc()).offset(offset).limit(limit).all()
    return {
        "total": total, "offset": offset, "limit": limit, "returned": len(rows),
        "has_more": offset + len(rows) < total,
        "points": [{"lat": r.latitude, "lon": r.longitude, "t": to_iso(r.gps_timestamp),
                    "acc": r.accuracy, "spd": r.speed, "battery": r.battery_percent} for r in rows],
    }
