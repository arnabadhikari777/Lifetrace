"""Dashboard session authentication helpers (owner-only, no registration)."""
from functools import wraps

from flask import jsonify, redirect, request, session, url_for

from app.extensions import db
from app.models.dashboard_user import DashboardUser


def _current_user() -> DashboardUser | None:
    uid = session.get("dashboard_user_id")
    if not uid:
        return None
    user = db.session.get(DashboardUser, uid)
    if user is None or not user.is_active:
        session.clear()
        return None
    return user


def is_logged_in() -> bool:
    return _current_user() is not None


def login_required(f):
    """HTML pages: redirect to the login form."""
    @wraps(f)
    def decorated(*args, **kwargs):
        if _current_user() is None:
            return redirect(url_for("dashboard_auth.login", next=request.full_path.rstrip("?")))
        return f(*args, **kwargs)
    return decorated


def api_login_required(f):
    """Dashboard JSON API: 401 JSON instead of a redirect."""
    @wraps(f)
    def decorated(*args, **kwargs):
        if _current_user() is None:
            return jsonify({"error": "unauthorized", "message": "Dashboard login required"}), 401
        return f(*args, **kwargs)
    return decorated
