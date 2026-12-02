"""Dashboard pages (owner login required)."""
from flask import current_app, redirect, render_template, url_for

from app.dashboard import dashboard_bp
from app.security.dashboard_auth import login_required


@dashboard_bp.route("/")
@login_required
def index():
    # All data is loaded by dashboard.js from the session-protected /dashboard/api endpoints,
    # so nothing private is ever embedded in the HTML itself.
    return render_template(
        "dashboard.html",
        maps_api_key=current_app.config.get("GOOGLE_MAPS_API_KEY", ""),
        default_timezone=current_app.config.get("DASHBOARD_TIMEZONE", "UTC"),
    )


@dashboard_bp.route("/device/<device_id>")
@login_required
def device_detail(device_id):
    return redirect(url_for("dashboard.index", device=device_id))
