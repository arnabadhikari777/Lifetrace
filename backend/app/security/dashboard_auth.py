"""Dashboard session authentication helpers."""
from functools import wraps

from flask import session, redirect, url_for, request, flash


def login_required(f):
    @wraps(f)
    def decorated(*args, **kwargs):
        if not session.get("dashboard_user_id"):
            return redirect(url_for("dashboard_auth.login", next=request.path))
        return f(*args, **kwargs)

    return decorated


def is_logged_in() -> bool:
    return bool(session.get("dashboard_user_id"))
