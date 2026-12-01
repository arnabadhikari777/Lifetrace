"""Dashboard login / logout."""
from flask import Blueprint, render_template, request, redirect, url_for, session, flash, current_app
from datetime import datetime, timezone

from app.extensions import db, limiter
from app.models.dashboard_user import DashboardUser
from app.security.password_hashing import verify_password, hash_password

auth_bp = Blueprint("dashboard_auth", __name__)


@auth_bp.route("/login", methods=["GET", "POST"])
@limiter.limit("20 per hour")
def login():
    if session.get("dashboard_user_id"):
        return redirect(url_for("dashboard.index"))

    error = None
    if request.method == "POST":
        username = (request.form.get("username") or "").strip()
        password = request.form.get("password") or ""
        user = DashboardUser.query.filter_by(username=username, is_active=True).first()
        if user and verify_password(user.password_hash, password):
            session.clear()
            session["dashboard_user_id"] = user.id
            session["dashboard_username"] = user.username
            session.permanent = True
            user.last_login_at = datetime.now(timezone.utc)
            db.session.commit()
            next_url = request.args.get("next") or url_for("dashboard.index")
            return redirect(next_url)
        error = "Invalid username or password"

    return render_template("login.html", error=error)


@auth_bp.route("/logout", methods=["POST", "GET"])
def logout():
    session.clear()
    return redirect(url_for("dashboard_auth.login"))


@auth_bp.route("/setup", methods=["GET", "POST"])
@limiter.limit("5 per hour")
def setup():
    """One-time admin setup when no users exist and no hash is pre-configured."""
    if DashboardUser.query.count() > 0:
        return redirect(url_for("dashboard_auth.login"))
    error = None
    if request.method == "POST":
        username = (request.form.get("username") or "admin").strip()
        password = request.form.get("password") or ""
        if len(password) < 10:
            error = "Password must be at least 10 characters"
        else:
            user = DashboardUser(username=username, password_hash=hash_password(password))
            db.session.add(user)
            db.session.commit()
            flash("Admin account created. Please log in.")
            return redirect(url_for("dashboard_auth.login"))
    return render_template("login.html", error=error, setup_mode=True)
