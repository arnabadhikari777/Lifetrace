"""Location payload schemas (documentation / validation helpers)."""
from typing import Any


def validate_coordinates(lat: Any, lon: Any) -> tuple[float, float]:
    lat_f = float(lat)
    lon_f = float(lon)
    if not (-90 <= lat_f <= 90) or not (-180 <= lon_f <= 180):
        raise ValueError("coordinates_out_of_range")
    return lat_f, lon_f
