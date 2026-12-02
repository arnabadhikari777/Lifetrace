"""Environment-driven configuration. No secrets live in source code.

Environment is chosen with APP_ENV (or the legacy FLASK_ENV):
  production (default) - strict: refuses to start with missing / placeholder secrets
  development          - random per-process secrets are generated if none are set
  testing              - used by the test-suite (explicit overrides)
"""
import os
import re
import secrets
from collections.abc import Mapping

from dotenv import load_dotenv

# LIFETRACE_ENV_FILE lets PythonAnywhere point at an .env outside the web-root.
load_dotenv(os.environ.get("LIFETRACE_ENV_FILE") or None)

# Values that must never be accepted as a production secret.
FORBIDDEN_SECRETS = {
    "", "change-me", "changeme", "change_me", "dev-only-insecure-key", "dev", "secret",
    "password", "your-secret-here", "replace-me", "todo", "test", "testing",
}
MIN_SECRET_LENGTH = 32


class ConfigError(RuntimeError):
    """Raised when the configuration is unsafe; the app refuses to start."""


def _bool(name: str, default: bool) -> bool:
    return os.environ.get(name, str(default)).strip().lower() in ("1", "true", "yes", "on")


def _int(name: str, default: int) -> int:
    try:
        return int(os.environ.get(name, default))
    except (TypeError, ValueError):
        return default


_KNOWN_ENVS = ("production", "development", "testing")
# Flask-style config keys: upper-case letters, digits and underscores, starting with a letter.
_CONFIG_KEY = re.compile(r"^[A-Z][A-Z0-9_]*$")


def load_overrides(source) -> dict:
    """Turn whatever the caller passed to create_app() into a plain dict of overrides.

    Accepted: None, any Mapping (kept exactly as given, as before), or a Flask-style
    config object - a class (inherited attributes included), an instance or a module.
    From an object only UPPER_CASE attributes are read (same rule as Flask's
    ``config.from_object``); lower-case, private and dunder attributes are ignored.
    Anything else (a string, a list, a number ...) is rejected instead of being guessed at.
    """
    if source is None:
        return {}
    if isinstance(source, Mapping):
        return dict(source)
    if isinstance(source, (str, bytes, bytearray, int, float, list, tuple, set, frozenset)):
        raise TypeError(
            "config_overrides must be a dict or a config class/object with UPPER_CASE attributes, "
            f"not {type(source).__name__}"
        )
    values = {}
    for name in dir(source):
        if not _CONFIG_KEY.match(name):
            continue
        try:
            values[name] = getattr(source, name)
        except AttributeError:      # e.g. a property that needs an instance
            continue
    return values


def resolve_env(explicit: str | None = None, overrides: Mapping | None = None) -> str:
    """Pick production / development / testing. Anything unknown fails closed to production.

    Test-mode shortcut: code that builds the app with ``TESTING = True`` in its overrides (the
    standard Flask convention, e.g. ``create_app(TestConfig)``) gets the testing environment, so
    it need not repeat ``env="testing"``. This can only be requested by the code that calls
    create_app() - never by an environment variable - and it never overrides an explicit
    ``env=`` argument, nor an APP_ENV / FLASK_ENV that says production (or anything unrecognised),
    so a production deployment keeps its strict secret validation.
    """
    requested = (explicit or os.environ.get("APP_ENV") or os.environ.get("FLASK_ENV") or "").strip().lower()
    if (not explicit and overrides is not None and overrides.get("TESTING") is True
            and requested in ("", "development", "testing")):
        return "testing"
    return requested if requested in _KNOWN_ENVS else "production"


def build_config(env: str) -> dict:
    """Read the environment *now* (not at import) so tests and WSGI can control it."""
    uri = os.environ.get("DATABASE_URL") or "sqlite:///lifetrace.db"
    engine_options = {"pool_pre_ping": True}
    if uri.startswith("sqlite"):
        # wait for a locked file instead of failing immediately (several web requests, one file)
        engine_options["connect_args"] = {"timeout": 30}

    cfg = {
        "APP_ENV": env,
        "SECRET_KEY": os.environ.get("FLASK_SECRET_KEY", ""),
        "DEVICE_TOKEN_PEPPER": os.environ.get("DEVICE_TOKEN_PEPPER", ""),
        "SQLALCHEMY_DATABASE_URI": uri,
        "SQLALCHEMY_TRACK_MODIFICATIONS": False,
        "SQLALCHEMY_ENGINE_OPTIONS": engine_options,
        "SESSION_COOKIE_SECURE": _bool("SESSION_COOKIE_SECURE", True),
        "SESSION_COOKIE_HTTPONLY": True,
        "SESSION_COOKIE_SAMESITE": "Lax",
        "PERMANENT_SESSION_LIFETIME": _int("DASHBOARD_SESSION_HOURS", 12) * 3600,
        "WTF_CSRF_TIME_LIMIT": 60 * 60 * 12,
        "DASHBOARD_ADMIN_USERNAME": os.environ.get("DASHBOARD_ADMIN_USERNAME", "admin"),
        "DASHBOARD_ADMIN_PASSWORD_HASH": os.environ.get("DASHBOARD_ADMIN_PASSWORD_HASH", ""),
        "DASHBOARD_TIMEZONE": os.environ.get("DASHBOARD_TIMEZONE", "UTC"),
        # One-time /setup page: in production it only exists when this token (min 16 chars) is set.
        "SETUP_TOKEN": os.environ.get("SETUP_TOKEN", ""),
        "AI_PRIMARY_PROVIDER": os.environ.get("AI_PRIMARY_PROVIDER", "gemini"),
        "AI_FAILOVER_PROVIDER": os.environ.get("AI_FAILOVER_PROVIDER", "openai"),
        "GEMINI_API_KEY": os.environ.get("GEMINI_API_KEY", ""),
        "OPENAI_API_KEY": os.environ.get("OPENAI_API_KEY", ""),
        "GOOGLE_MAPS_API_KEY": os.environ.get("GOOGLE_MAPS_API_KEY", ""),
        # rate limiting (Flask-Limiter reads the RATELIMIT_* keys)
        "RATELIMIT_STORAGE_URI": os.environ.get("RATE_LIMIT_STORAGE_URI", "memory://"),
        "RATELIMIT_DEFAULT": os.environ.get("RATE_LIMIT_DEFAULT", "1000 per hour;120 per minute"),
        "RATELIMIT_ENABLED": True,
        "TRUSTED_PROXY_COUNT": _int("TRUSTED_PROXY_COUNT", 1 if env == "production" else 0),
        # sync / status
        "MAX_GPS_BATCH_SIZE": _int("MAX_GPS_BATCH_SIZE", 500),
        "MAX_SYNC_BATCH_SIZE": _int("MAX_SYNC_BATCH_SIZE", 500),
        "LIVE_LOCATION_STALE_SECONDS": _int("LIVE_LOCATION_STALE_SECONDS", 300),   # online <= this
        "DEVICE_OFFLINE_SECONDS": _int("DEVICE_OFFLINE_SECONDS", 3600),             # stale <= this < offline
        "MAX_MAP_POINTS": _int("MAX_MAP_POINTS", 3000),
        "MAX_FUTURE_SKEW_SECONDS": _int("MAX_FUTURE_SKEW_SECONDS", 24 * 3600),
    }

    if env == "development":
        # Never fall back to a fixed, guessable value: use a random one for this process only.
        if cfg["SECRET_KEY"] in FORBIDDEN_SECRETS:
            cfg["SECRET_KEY"] = secrets.token_hex(32)
        if cfg["DEVICE_TOKEN_PEPPER"] in FORBIDDEN_SECRETS:
            cfg["DEVICE_TOKEN_PEPPER"] = secrets.token_hex(32)
        cfg["SESSION_COOKIE_SECURE"] = _bool("SESSION_COOKIE_SECURE", False)
    return cfg


def validate_config(cfg: dict) -> None:
    """Fail closed: production must have real secrets. Called for every non-testing app."""
    problems = []
    for key in ("SECRET_KEY", "DEVICE_TOKEN_PEPPER"):
        value = (cfg.get(key) or "").strip()
        if value.lower() in FORBIDDEN_SECRETS:
            problems.append(f"{key} is missing or a placeholder value")
        elif len(value) < MIN_SECRET_LENGTH:
            problems.append(f"{key} must be at least {MIN_SECRET_LENGTH} characters")
    if cfg.get("SECRET_KEY") and cfg.get("SECRET_KEY") == cfg.get("DEVICE_TOKEN_PEPPER"):
        problems.append("SECRET_KEY and DEVICE_TOKEN_PEPPER must be different values")
    if problems:
        raise ConfigError(
            "Refusing to start with unsafe configuration: " + "; ".join(problems) +
            ". Generate values with:  python -c \"import secrets; print(secrets.token_hex(32))\""
        )
