"""Dashboard blueprint."""
from flask import Blueprint

dashboard_bp = Blueprint(
    "dashboard",
    __name__,
    template_folder="templates",
    static_folder="static",
)

from app.dashboard import views  # noqa: E402, F401
