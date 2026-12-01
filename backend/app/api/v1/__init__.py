"""API v1 blueprint."""
from flask import Blueprint

api_v1_bp = Blueprint("api_v1", __name__)

from app.api.v1 import device_routes  # noqa: E402, F401
from app.api.v1 import location_routes  # noqa: E402, F401
from app.api.v1 import sync_routes  # noqa: E402, F401
from app.api.v1 import history_routes  # noqa: E402, F401
from app.api.v1 import ai_routes  # noqa: E402, F401
from app.api.v1 import dashboard_api_routes  # noqa: E402, F401
