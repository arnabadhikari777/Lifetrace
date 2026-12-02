"""Idempotent batch ingestion from the phone.

Contract with the Android app (see docs): every response lists `accepted_ids` - the ids the
server has durably stored (newly inserted OR already present). The phone marks ONLY those as
synced. Rejected records come back in `errors` and stay pending on the phone.
"""
from flask import current_app
from sqlalchemy.exc import IntegrityError

from app.extensions import db
from app.models.device import Device
from app.models.gps_record import GpsRecord
from app.models.travel_session import TravelSession
from app.models.visited_place import PlaceVisit, VisitedPlace
from app.utils.time_utils import as_utc, utc_now
from app.utils.validation import (
    MOVEMENT_TYPES, ValidationError, optional_float, optional_int, optional_str,
    parse_coordinates, parse_timestamp, require_id,
)


class BatchTooLarge(Exception):
    pass


def _check_size(items, key="MAX_SYNC_BATCH_SIZE"):
    limit = int(current_app.config.get(key, 500))
    if len(items) > limit:
        raise BatchTooLarge(f"batch of {len(items)} exceeds limit {limit}")


def _touch(device: Device):
    now = utc_now()
    device.last_contact_at = now
    device.last_sync_at = now


# ------------------------------------------------------------------ GPS

def _build_gps(device: Device, item: dict) -> GpsRecord:
    record_id = require_id(item.get("record_id"), "record_id")
    lat, lon = parse_coordinates(item.get("latitude"), item.get("longitude"))
    ts = parse_timestamp(item.get("gps_timestamp"), "timestamp")
    return GpsRecord(
        record_id=record_id, device_id=device.id, latitude=lat, longitude=lon,
        accuracy=optional_float(item.get("accuracy"), 0, 1e6),
        speed=optional_float(item.get("speed"), 0, 400),
        altitude=optional_float(item.get("altitude"), -1000, 100000),
        bearing=optional_float(item.get("bearing"), 0, 360),
        battery_percent=optional_int(item.get("battery_percent"), 0, 100),
        provider=optional_str(item.get("provider"), 32),
        gps_timestamp=ts, server_received_at=utc_now(),
    )


def ingest_gps_batch(device: Device, records: list) -> dict:
    _check_size(records, "MAX_GPS_BATCH_SIZE")
    accepted: list[str] = []
    errors: list[dict] = []
    inserted = skipped = 0

    valid: dict[str, GpsRecord] = {}
    for item in records:
        rid = item.get("record_id") if isinstance(item, dict) else None
        if not isinstance(item, dict):
            errors.append({"id": None, "error": "invalid_record"})
            continue
        try:
            row = _build_gps(device, item)
        except ValidationError as e:
            errors.append({"id": rid if isinstance(rid, str) else None, "error": str(e)})
            continue
        if row.record_id in valid:            # duplicate inside the same batch
            skipped += 1
            accepted.append(row.record_id)
            continue
        valid[row.record_id] = row

    if valid:
        existing = {
            r.record_id: r.device_id
            for r in db.session.query(GpsRecord.record_id, GpsRecord.device_id)
            .filter(GpsRecord.record_id.in_(list(valid.keys()))).all()
        }
        fresh = []
        for rid, row in valid.items():
            if rid in existing:
                if existing[rid] == device.id:
                    skipped += 1
                    accepted.append(rid)
                else:
                    errors.append({"id": rid, "error": "id_conflict"})
            else:
                fresh.append(row)

        if fresh:
            try:
                db.session.add_all(fresh)
                _touch(device)
                db.session.commit()
                inserted += len(fresh)
                accepted.extend(r.record_id for r in fresh)
            except IntegrityError:
                # A concurrent retry inserted some of them first: fall back to one-by-one.
                db.session.rollback()
                for row in fresh:
                    try:
                        with db.session.begin_nested():
                            db.session.add(row)
                        inserted += 1
                        accepted.append(row.record_id)
                    except IntegrityError:
                        owner = db.session.query(GpsRecord.device_id).filter_by(record_id=row.record_id).scalar()
                        if owner == device.id:
                            skipped += 1
                            accepted.append(row.record_id)
                        else:
                            errors.append({"id": row.record_id, "error": "id_conflict"})
                _touch(device)
                db.session.commit()
            return _gps_result(inserted, skipped, accepted, errors, len(records))

    _touch(device)
    db.session.commit()
    return _gps_result(inserted, skipped, accepted, errors, len(records))


def _gps_result(inserted, skipped, accepted, errors, total):
    return {"inserted": inserted, "skipped": skipped, "accepted_ids": accepted,
            "errors": errors, "total_received": total}


# ------------------------------------------------------------------ places

def upsert_places(device: Device, items: list) -> dict:
    _check_size(items)
    accepted, errors = [], []
    inserted = updated = 0
    for item in items:
        pid = item.get("place_id") if isinstance(item, dict) else None
        try:
            if not isinstance(item, dict):
                raise ValidationError("invalid_record")
            pid = require_id(pid, "place_id")
            lat, lon = parse_coordinates(item.get("latitude"), item.get("longitude"))
            existing = VisitedPlace.query.filter_by(place_id=pid).first()
            if existing is not None and existing.device_id != device.id:
                raise ValidationError("id_conflict")
            fields = dict(
                name=optional_str(item.get("name"), 128) or "Place",
                latitude=lat, longitude=lon,
                radius_meters=optional_float(item.get("radius_meters"), 1, 100000) or 50.0,
                visit_count=optional_int(item.get("visit_count"), 0, 10**9) or 0,
                total_duration_seconds=optional_int(item.get("total_duration_seconds"), 0, 10**10) or 0,
                first_visit_at=_opt_ts(item.get("first_visit_at")),
                last_visit_at=_opt_ts(item.get("last_visit_at")),
            )
            if existing is None:
                db.session.add(VisitedPlace(place_id=pid, device_id=device.id, **fields))
                inserted += 1
            else:
                for k, v in fields.items():
                    setattr(existing, k, v)       # the phone is the source of truth
                existing.updated_at = utc_now()
                updated += 1
            accepted.append(pid)
        except ValidationError as e:
            errors.append({"id": pid if isinstance(pid, str) else None, "error": str(e)})
    _touch(device)
    db.session.commit()
    return {"inserted": inserted, "updated": updated, "skipped": 0, "accepted_ids": accepted, "errors": errors}


# ------------------------------------------------------------------ visits

def upsert_visits(device: Device, items: list) -> dict:
    _check_size(items)
    accepted, errors = [], []
    inserted = updated = skipped = 0
    for item in items:
        vid = item.get("visit_id") if isinstance(item, dict) else None
        try:
            if not isinstance(item, dict):
                raise ValidationError("invalid_record")
            vid = require_id(vid, "visit_id")
            place_ref = require_id(item.get("place_id"), "place_id")
            place = VisitedPlace.query.filter_by(place_id=place_ref, device_id=device.id).first()
            if place is None:
                raise ValidationError("unknown_place")      # phone uploads places first; retried later
            arrival = parse_timestamp(item.get("arrival_time"), "arrival_time")
            departure = parse_timestamp(item["departure_time"], "departure_time") if item.get("departure_time") else None
            last_seen = parse_timestamp(item["last_seen_time"], "last_seen_time") if item.get("last_seen_time") else None
            if departure is not None and departure < arrival:
                raise ValidationError("departure_before_arrival")
            lat = lon = None
            if item.get("latitude") is not None or item.get("longitude") is not None:
                lat, lon = parse_coordinates(item.get("latitude"), item.get("longitude"))
            existing = PlaceVisit.query.filter_by(visit_id=vid).first()
            if existing is not None and existing.device_id != device.id:
                raise ValidationError("id_conflict")
            complete = bool(item.get("is_complete"))
            if existing is not None and existing.is_complete and not complete:
                skipped += 1                                  # stale partial update: keep the final one
                accepted.append(vid)
                continue
            fields = dict(
                place_id=place.id, arrival_time=arrival, departure_time=departure, last_seen_time=last_seen,
                latitude=lat, longitude=lon,
                mean_accuracy=optional_float(item.get("mean_accuracy"), 0, 1e6),
                point_count=optional_int(item.get("point_count"), 0, 10**9),
                duration_seconds=optional_int(item.get("duration_seconds"), 0, 10**10),
                is_complete=complete,
            )
            if existing is None:
                db.session.add(PlaceVisit(visit_id=vid, device_id=device.id, **fields))
                inserted += 1
            else:
                for k, v in fields.items():
                    setattr(existing, k, v)
                existing.updated_at = utc_now()
                updated += 1
            accepted.append(vid)
        except ValidationError as e:
            errors.append({"id": vid if isinstance(vid, str) else None, "error": str(e)})
    _touch(device)
    db.session.commit()
    return {"inserted": inserted, "updated": updated, "skipped": skipped, "accepted_ids": accepted, "errors": errors}


# ------------------------------------------------------------------ sessions

def upsert_sessions(device: Device, items: list) -> dict:
    _check_size(items)
    accepted, errors = [], []
    inserted = updated = skipped = 0
    for item in items:
        sid = item.get("session_id") if isinstance(item, dict) else None
        try:
            if not isinstance(item, dict):
                raise ValidationError("invalid_record")
            sid = require_id(sid, "session_id")
            start = parse_timestamp(item.get("start_time"), "start_time")
            end = parse_timestamp(item["end_time"], "end_time") if item.get("end_time") else None
            if end is not None and end < start:
                raise ValidationError("end_before_start")
            coords = {}
            for prefix in ("start", "end"):
                la, lo = item.get(f"{prefix}_latitude"), item.get(f"{prefix}_longitude")
                if la is not None or lo is not None:
                    coords[f"{prefix}_latitude"], coords[f"{prefix}_longitude"] = parse_coordinates(la, lo)
                else:
                    coords[f"{prefix}_latitude"] = coords[f"{prefix}_longitude"] = None
            existing = TravelSession.query.filter_by(session_id=sid).first()
            if existing is not None and existing.device_id != device.id:
                raise ValidationError("id_conflict")
            complete = bool(item.get("is_complete"))
            if existing is not None and existing.is_complete and not complete:
                skipped += 1
                accepted.append(sid)
                continue
            mt = item.get("movement_type")
            fields = dict(
                start_time=start, end_time=end, is_complete=complete,
                duration_seconds=optional_int(item.get("duration_seconds"), 0, 10**10),
                distance_meters=optional_float(item.get("distance_meters"), 0, 1e8),
                movement_type=mt if mt in MOVEMENT_TYPES else "unknown",
                point_count=optional_int(item.get("point_count"), 0, 10**9) or 0,
                **coords,
            )
            if existing is None:
                db.session.add(TravelSession(session_id=sid, device_id=device.id, **fields))
                inserted += 1
            else:
                for k, v in fields.items():
                    setattr(existing, k, v)
                existing.updated_at = utc_now()
                updated += 1
            accepted.append(sid)
        except ValidationError as e:
            errors.append({"id": sid if isinstance(sid, str) else None, "error": str(e)})
    _touch(device)
    db.session.commit()
    return {"inserted": inserted, "updated": updated, "skipped": skipped, "accepted_ids": accepted, "errors": errors}


def _opt_ts(v):
    if not v:
        return None
    try:
        return parse_timestamp(v, "timestamp")
    except ValidationError:
        return None
