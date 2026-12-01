"""Place queries."""
from app.models.visited_place import VisitedPlace


def list_for_device(device_id: int):
    return VisitedPlace.query.filter_by(device_id=device_id).all()
