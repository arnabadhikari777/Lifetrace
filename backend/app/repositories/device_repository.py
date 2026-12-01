"""Device queries."""
from app.models.device import Device


def find_by_device_id(device_id: str) -> Device | None:
    return Device.query.filter_by(device_id=device_id).first()
