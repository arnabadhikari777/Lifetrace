"""Historical GPS batch synchronization with duplicate prevention."""
from datetime import datetime

from app.extensions import db
from app.models.gps_record import GpsRecord
from app.models.device import Device
from app.utils.time_utils import utc_now, parse_iso_datetime
from flask import current_app


def ingest_gps_batch(device: Device, records: list[dict]) -> dict:
    """Insert GPS records idempotently. Returns counts."""
    max_batch = current_app.config.get("MAX_GPS_BATCH_SIZE", 500)
    if len(records) > max_batch:
        records = records[:max_batch]

    inserted = 0
    skipped = 0
    errors = []

    existing_ids = {
        r.record_id
        for r in GpsRecord.query.filter(
            GpsRecord.device_id == device.id,
            GpsRecord.record_id.in_([x.get("record_id") for x in records if x.get("record_id")]),
        ).all()
    }

    for item in records:
        record_id = item.get("record_id")
        if not record_id:
            errors.append({"record": item, "error": "missing_record_id"})
            continue
        if record_id in existing_ids:
            skipped += 1
            continue

        try:
            lat = float(item["latitude"])
            lon = float(item["longitude"])
        except (KeyError, TypeError, ValueError):
            errors.append({"record_id": record_id, "error": "invalid_coordinates"})
            continue

        if not (-90 <= lat <= 90) or not (-180 <= lon <= 180):
            errors.append({"record_id": record_id, "error": "coordinates_out_of_range"})
            continue

        ts = parse_iso_datetime(item.get("gps_timestamp"))
        if ts is None:
            errors.append({"record_id": record_id, "error": "invalid_timestamp"})
            continue

        rec = GpsRecord(
            record_id=record_id,
            device_id=device.id,
            latitude=lat,
            longitude=lon,
            accuracy=_safe_float(item.get("accuracy")),
            speed=_safe_float(item.get("speed")),
            altitude=_safe_float(item.get("altitude")),
            bearing=_safe_float(item.get("bearing")),
            battery_percent=_safe_int(item.get("battery_percent")),
            provider=item.get("provider"),
            gps_timestamp=ts,
            server_received_at=utc_now(),
        )
        db.session.add(rec)
        existing_ids.add(record_id)
        inserted += 1

    device.last_contact_at = utc_now()
    db.session.commit()
    return {
        "inserted": inserted,
        "skipped": skipped,
        "errors": errors,
        "total_received": len(records),
    }


def _safe_float(v):
    try:
        return float(v) if v is not None else None
    except (TypeError, ValueError):
        return None


def _safe_int(v):
    try:
        return int(v) if v is not None else None
    except (TypeError, ValueError):
        return None
