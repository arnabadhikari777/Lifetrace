"""GPS record queries."""
from app.models.gps_record import GpsRecord


def count_for_device(device_id: int) -> int:
    return GpsRecord.query.filter_by(device_id=device_id).count()
