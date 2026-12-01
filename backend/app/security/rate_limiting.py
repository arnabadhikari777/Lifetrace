"""Rate-limiting helpers (uses the global Flask-Limiter instance)."""
from app.extensions import limiter


def get_limiter():
    return limiter
