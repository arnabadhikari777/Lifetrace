"""Environment-driven configuration. No secrets in source code."""
import os

from dotenv import load_dotenv

load_dotenv()


class Config:
    SECRET_KEY = os.environ.get("FLASK_SECRET_KEY", "dev-only-insecure-key")
    SQLALCHEMY_DATABASE_URI = os.environ.get("DATABASE_URL", "sqlite:///lifetrace.db")
    SQLALCHEMY_TRACK_MODIFICATIONS = False
    SQLALCHEMY_ENGINE_OPTIONS = {
        "pool_pre_ping": True,
    }

    SESSION_COOKIE_SECURE = os.environ.get("SESSION_COOKIE_SECURE", "true").lower() == "true"
    SESSION_COOKIE_HTTPONLY = True
    SESSION_COOKIE_SAMESITE = "Lax"
    PERMANENT_SESSION_LIFETIME = 60 * 60 * 12  # 12 hours

    DEVICE_TOKEN_PEPPER = os.environ.get("DEVICE_TOKEN_PEPPER", "change-me")
    DASHBOARD_ADMIN_USERNAME = os.environ.get("DASHBOARD_ADMIN_USERNAME", "admin")
    DASHBOARD_ADMIN_PASSWORD_HASH = os.environ.get("DASHBOARD_ADMIN_PASSWORD_HASH", "")

    AI_PRIMARY_PROVIDER = os.environ.get("AI_PRIMARY_PROVIDER", "gemini")
    AI_FAILOVER_PROVIDER = os.environ.get("AI_FAILOVER_PROVIDER", "openai")
    GEMINI_API_KEY = os.environ.get("GEMINI_API_KEY", "")
    OPENAI_API_KEY = os.environ.get("OPENAI_API_KEY", "")
    GOOGLE_MAPS_API_KEY = os.environ.get("GOOGLE_MAPS_API_KEY", "")

    RATE_LIMIT_STORAGE_URI = os.environ.get("RATE_LIMIT_STORAGE_URI", "memory://")
    MAX_GPS_BATCH_SIZE = int(os.environ.get("MAX_GPS_BATCH_SIZE", "500"))
    LIVE_LOCATION_STALE_SECONDS = int(os.environ.get("LIVE_LOCATION_STALE_SECONDS", "300"))
