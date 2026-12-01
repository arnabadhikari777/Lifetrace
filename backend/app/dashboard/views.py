"""Dashboard main views."""
from flask import render_template, current_app

from app.dashboard import dashboard_bp
from app.security.dashboard_auth import login_required
from app.models.device import Device
from app.services.history_service import device_status_summary


@dashboard_bp.route("/")
@login_required
def index():
    devices = Device.query.order_by(Device.last_contact_at.desc().nullslast()).all()
    summaries = [device_status_summary(d) for d in devices]
    maps_key = current_app.config.get("GOOGLE_MAPS_API_KEY", "")
    return render_template(
        "dashboard.html",
        devices=summaries,
        maps_api_key=maps_key,
    )


@dashboard_bp.route("/device/<device_id>")
@login_required
def device_detail(device_id):
    device = Device.query.filter_by(device_id=device_id).first_or_404()
    summary = device_status_summary(device)
    maps_key = current_app.config.get("GOOGLE_MAPS_API_KEY", "")
    return render_template(
        "dashboard.html",
        devices=[summary],
        selected_device=device_id,
        maps_api_key=maps_key,
    )
