"""Strict input validation for everything the phone sends."""
import math
import re
from datetime import datetime, timedelta, timezone

from flask import current_app

from app.utils.time_utils import parse_iso_datetime, utc_now

ID_RE = re.compile(r"^[A-Za-z0-9_.:\-]{1,64}$")
MOVEMENT_TYPES = {"walking", "vehicle", "mixed", "unknown"}
TRACKING_STATUSES = {
    "STOPPED", "ACTIVE", "WAITING_FOR_GPS", "PERMISSION_MISSING", "NEEDS_MANUAL_RESUME", "ERROR",
}
MIN_VALID_TIME = datetime(2000, 1, 1, tzinfo=timezone.utc)


class ValidationError(ValueError):
    """Carries a short machine-readable code."""


def _number(v):
    if isinstance(v, bool) or v is None:
        return None
    if isinstance(v, (int, float)):
        f = float(v)
    elif isinstance(v, str):
        try:
            f = float(v)
        except ValueError:
            return None
    else:
        return None
    return f if math.isfinite(f) else None


def require_id(value, field="id") -> str:
    if not isinstance(value, str) or not ID_RE.match(value):
        raise ValidationError(f"invalid_{field}")
    return value


def parse_coordinates(lat, lon) -> tuple[float, float]:
    la, lo = _number(lat), _number(lon)
    if la is None or lo is None:
        raise ValidationError("invalid_coordinates")
    if not (-90.0 <= la <= 90.0) or not (-180.0 <= lo <= 180.0):
        raise ValidationError("coordinates_out_of_range")
    return la, lo


def parse_timestamp(value, field="timestamp") -> datetime:
    dt = parse_iso_datetime(value) if isinstance(value, str) else None
    if dt is None:
        raise ValidationError(f"invalid_{field}")
    if dt < MIN_VALID_TIME:
        raise ValidationError(f"{field}_too_old")
    skew = int(current_app.config.get("MAX_FUTURE_SKEW_SECONDS", 86400))
    if dt > utc_now() + timedelta(seconds=skew):
        raise ValidationError(f"{field}_in_future")
    return dt


def optional_float(v, lo=None, hi=None):
    """Optional metadata: garbage becomes None instead of losing the whole location."""
    f = _number(v)
    if f is None:
        return None
    if lo is not None and f < lo:
        return None
    if hi is not None and f > hi:
        return None
    return f


def optional_int(v, lo=None, hi=None):
    f = optional_float(v, lo, hi)
    return None if f is None else int(f)


def optional_str(v, max_len):
    if not isinstance(v, str):
        return None
    v = v.strip()
    return v[:max_len] if v else None
