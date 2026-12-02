"""Dashboard login / logout / one-time owner setup (single owner; no public registration).

/setup is a guarded, ONE-TIME page. It exists only while no dashboard user exists and the owner is
not defined by DASHBOARD_ADMIN_PASSWORD_HASH; in production it additionally needs SETUP_TOKEN.
Otherwise it answers 404 like any unknown URL. POST is CSRF-protected (global CSRFProtect),
rate-limited, enforces a minimum password length and stores an argon2 hash only.
"""
import re
from datetime import datetime, timezone
from hmac import compare_digest

from flask import Blueprint, abort, current_app, redirect, render_template, request, session, url_for
from sqlalchemy.exc import SQLAlchemyError

from app.cli import MIN_PASSWORD_LENGTH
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


# ----------------------------------------------------------------------------- one-time setup
MIN_SETUP_TOKEN_LENGTH = 16
MAX_PASSWORD_LENGTH = 256          # bounds the work an unauthenticated request can make argon2 do
_USERNAME_RE = re.compile(r"^[A-Za-z0-9._@-]{1,64}$")


def _setup_token() -> str:
    """The configured setup token, or "" when unset / too short to count."""
    token = (current_app.config.get("SETUP_TOKEN") or "").strip()
    return token if len(token) >= MIN_SETUP_TOKEN_LENGTH else ""


def _setup_available() -> bool:
    """True only while the one-time setup may be used."""
    cfg = current_app.config
    if (cfg.get("DASHBOARD_ADMIN_PASSWORD_HASH") or "").strip().startswith("$argon2"):
        return False                                   # owner is defined by the environment
    # Production never offers an open, first-visitor-wins setup page: a token is mandatory there.
    if cfg.get("APP_ENV") not in ("testing", "development") and not _setup_token():
        return False
    try:
        return db.session.query(DashboardUser.id).first() is None
    except SQLAlchemyError:                            # e.g. migrations not applied yet
        db.session.rollback()
        current_app.logger.exception("Setup check failed; /setup stays unavailable")
        return False


@auth_bp.route("/setup", methods=["GET", "POST"])
@limiter.limit("5 per 15 minutes", methods=["POST"])
def setup():
    if not _setup_available():
        abort(404)
    token = _setup_token()
    error, status = None, 200
    if request.method == "POST":
        username = (request.form.get("username") or "").strip()
        password = request.form.get("password") or ""
        confirm = request.form.get("password_confirm")        # optional typo guard in the form
        if token and not compare_digest((request.form.get("setup_token") or "").strip().encode(), token.encode()):
            error, status = "Invalid setup token.", 403
        elif not _USERNAME_RE.match(username):
            error, status = "Username: 1-64 characters (letters, digits, . _ @ -).", 400
        elif not MIN_PASSWORD_LENGTH <= len(password) <= MAX_PASSWORD_LENGTH:
            error, status = (f"Password must be {MIN_PASSWORD_LENGTH}-{MAX_PASSWORD_LENGTH} characters.", 400)
        elif confirm is not None and confirm != password:
            error, status = "The two passwords do not match.", 400
        else:
            password_hash = hash_password(password)
            if not _setup_available():                        # re-check: someone may have finished meanwhile
                abort(404)
            try:
                db.session.add(DashboardUser(username=username, password_hash=password_hash))
                db.session.commit()
            except SQLAlchemyError:
                db.session.rollback()
                current_app.logger.exception("Creating the dashboard owner failed")
                error, status = "Could not create the account. Try again.", 500
            else:
                current_app.logger.warning("Dashboard owner '%s' created through /setup", username)
                session.clear()
                return redirect(url_for("dashboard_auth.login"))
    return render_template("setup.html", error=error, token_required=bool(token)), status
