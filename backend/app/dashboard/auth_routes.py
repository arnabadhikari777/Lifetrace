"""Dashboard login / logout (single owner; no public registration, no web 'setup' page)."""
from datetime import datetime, timezone

from flask import Blueprint, current_app, redirect, render_template, request, session, url_for

from app.extensions import db, limiter
from app.models.dashboard_user import DashboardUser
from app.security.password_hashing import hash_password, verify_password

auth_bp = Blueprint("dashboard_auth", __name__)

_dummy_hash = None


def _dummy():
    """Verified against when the user does not exist, so timing does not reveal valid usernames."""
    global _dummy_hash
    if _dummy_hash is None:
        _dummy_hash = hash_password("not-a-real-password")
    return _dummy_hash


def sync_admin_from_config() -> None:
    """If DASHBOARD_ADMIN_PASSWORD_HASH is set, it is the source of truth for the owner account."""
    cfg = current_app.config
    pw_hash = (cfg.get("DASHBOARD_ADMIN_PASSWORD_HASH") or "").strip()
    if not pw_hash.startswith("$argon2"):
        return
    username = (cfg.get("DASHBOARD_ADMIN_USERNAME") or "admin").strip() or "admin"
    user = DashboardUser.query.filter_by(username=username).first()
    if user is None:
        db.session.add(DashboardUser(username=username, password_hash=pw_hash))
        db.session.commit()
    elif user.password_hash != pw_hash:
        user.password_hash = pw_hash
        db.session.commit()


def _safe_next(target: str | None) -> str:
    """Only same-site relative paths (prevents open redirects)."""
    if target and target.startswith("/") and not target.startswith("//") and "\\" not in target:
        return target
    return url_for("dashboard.index")


@auth_bp.route("/login", methods=["GET", "POST"])
@limiter.limit("10 per 15 minutes", methods=["POST"])
def login():
    if session.get("dashboard_user_id"):
        return redirect(url_for("dashboard.index"))
    error = None
    if request.method == "POST":
        sync_admin_from_config()
        username = (request.form.get("username") or "").strip()
        password = request.form.get("password") or ""
        user = DashboardUser.query.filter_by(username=username, is_active=True).first()
        ok = verify_password(user.password_hash if user else _dummy(), password) and user is not None
        if ok:
            session.clear()                      # new session: prevents fixation
            session["dashboard_user_id"] = user.id
            session["dashboard_username"] = user.username
            session.permanent = True
            user.last_login_at = datetime.now(timezone.utc)
            db.session.commit()
            return redirect(_safe_next(request.args.get("next")))
        error = "Invalid username or password"
    return render_template("login.html", error=error)


@auth_bp.route("/logout", methods=["POST"])
def logout():
    """POST + CSRF only: a link or image tag on another site cannot log the owner out."""
    session.clear()
    return redirect(url_for("dashboard_auth.login"))
