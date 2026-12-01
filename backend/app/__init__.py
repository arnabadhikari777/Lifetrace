"""LifeTrace AI Flask application factory."""
import logging

from flask import Flask, jsonify
from flask_wtf.csrf import CSRFProtect

from app.config import Config
from app.extensions import db, migrate, limiter

csrf = CSRFProtect()


def create_app(config_object=Config):
    app = Flask(
        __name__,
        template_folder="dashboard/templates",
        static_folder="dashboard/static",
        static_url_path="/static",
    )
    app.config.from_object(config_object)

    db.init_app(app)
    migrate.init_app(app, db)
    limiter.init_app(app)
    csrf.init_app(app)

    logging.basicConfig(level=logging.INFO)
    app.logger.setLevel(logging.INFO)

    from app.api.v1 import api_v1_bp
    from app.dashboard import dashboard_bp
    from app.dashboard.auth_routes import auth_bp

    app.register_blueprint(api_v1_bp, url_prefix="/api/v1")
    app.register_blueprint(dashboard_bp)
    app.register_blueprint(auth_bp)

    # Exempt the entire device-authenticated API from CSRF.
    # Dashboard browser forms remain protected.
    csrf.exempt(api_v1_bp)

    @app.errorhandler(400)
    def bad_request(e):
        return jsonify({"error": "bad_request", "message": str(getattr(e, "description", e))}), 400

    @app.errorhandler(401)
    def unauthorized(e):
        return jsonify({"error": "unauthorized", "message": "Authentication required"}), 401

    @app.errorhandler(403)
    def forbidden(e):
        return jsonify({"error": "forbidden", "message": "Access denied"}), 403

    @app.errorhandler(404)
    def not_found(e):
        return jsonify({"error": "not_found", "message": "Resource not found"}), 404

    @app.errorhandler(429)
    def rate_limited(e):
        return jsonify({"error": "rate_limited", "message": "Too many requests"}), 429

    @app.errorhandler(500)
    def internal_error(e):
        app.logger.exception("Internal server error")
        return jsonify({"error": "internal_error", "message": "An unexpected error occurred"}), 500

    # Schema is managed exclusively by Flask-Migrate / Alembic.
    # Do NOT call db.create_all() here — it bypasses migration versioning.
    with app.app_context():
        _ensure_admin_user(app)

    return app


def _ensure_admin_user(app):
    """Create the dashboard admin user if a password hash is configured and no user exists."""
    from app.models.dashboard_user import DashboardUser

    username = app.config.get("DASHBOARD_ADMIN_USERNAME") or "admin"
    password_hash = app.config.get("DASHBOARD_ADMIN_PASSWORD_HASH") or ""
    if not password_hash:
        return
    existing = DashboardUser.query.filter_by(username=username).first()
    if existing:
        return
    user = DashboardUser(username=username, password_hash=password_hash)
    db.session.add(user)
    db.session.commit()
    app.logger.info("Dashboard admin user created: %s", username)
