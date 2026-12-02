"""Timezone-aware time utilities. All server storage is UTC."""
import re
from datetime import datetime, timezone
from typing import Optional

_FRACTION = re.compile(r"(\.\d+)")


def utc_now() -> datetime:
    return datetime.now(timezone.utc)


def as_utc(dt: datetime | None) -> datetime | None:
    """SQLite returns naive datetimes; everything we store is UTC, so re-attach UTC."""
    if dt is None:
        return None
    if dt.tzinfo is None:
        return dt.replace(tzinfo=timezone.utc)
    return dt.astimezone(timezone.utc)


def parse_iso_datetime(value: str | None) -> Optional[datetime]:
    """Parse ISO-8601 (with 'Z', offsets, or any fractional-second length). Returns UTC or None."""
    if not value or not isinstance(value, str):
        return None
    try:
        v = value.strip()
        if v.endswith(("Z", "z")):
            v = v[:-1] + "+00:00"
        # Python < 3.11 only accepts 3 or 6 fractional digits: normalise to 6.
        m = _FRACTION.search(v)
        if m:
            frac = m.group(1)[1:][:6].ljust(6, "0")
            v = v[:m.start()] + "." + frac + v[m.end():]
        dt = datetime.fromisoformat(v)
        if dt.tzinfo is None:
            dt = dt.replace(tzinfo=timezone.utc)
        return dt.astimezone(timezone.utc)
    except (ValueError, TypeError):
        return None


def to_iso(dt: datetime | None) -> str | None:
    if dt is None:
        return None
    return as_utc(dt).isoformat().replace("+00:00", "Z")
