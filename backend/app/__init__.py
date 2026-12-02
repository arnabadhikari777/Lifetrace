"""LifeTrace AI Flask application factory."""
import logging

from flask import Flask, jsonify, request, render_template_string
from flask_wtf.csrf import CSRFProtect, CSRFError
from sqlalchemy import event
from sqlalchemy.engine import Engine
from werkzeug.middleware.proxy_fix import ProxyFix

from app.config import build_config, load_overrides, resolve_env, validate_config
from app.extensions import db, migrate, limiter

csrf = CSRFProtect()


@event.listens_for(Engine, "connect")
def _sqlite_pragmas(dbapi_connection, _record):
    """SQLite: enforce foreign keys (ON DELETE CASCADE) – off by default in SQLite."""
    if dbapi_connection.__class__.__module__.startswith("sqlite3"):
        cur = dbapi_connection.cursor()
        cur.execute("PRAGMA foreign_keys=ON")
        cur.close()


def create_app(config_overrides: "dict | type | object | None" = None, env: str | None = None) -> Flask:
    """
    Build the app.  Production (default) refuses to start without real secrets.
    Tests pass env="testing" plus explicit overrides.

    ``config_overrides`` may be a dict or a Flask-style config class/object (only its UPPER_CASE
    attributes are used). Code that sets ``TESTING = True`` there gets the testing environment
    (see config.resolve_env); every other caller is validated exactly as before.
    """
    overrides = load_overrides(config_overrides)
    resolved = resolve_env(env, overrides)
    cfg = build_config(resolved)
    cfg.update(overrides)
    if resolved != "testing":
        validate_config(cfg)

    app = Flask(
        __name__,
        template_folder="dashboard/templates",
        static_folder="dashboard/static",
        static_url_path="/static",
    )
    app.config.update(cfg)

    proxies = int(app.config.get("TRUSTED_PROXY_COUNT") or 0)
    if proxies > 0:
        # PythonAnywhere sits behind a proxy: needed for the real client IP (rate limiting) and https.
        app.wsgi_app = ProxyFix(app.wsgi_app, x_for=proxies, x_proto=proxies, x_host=proxies)

    db.init_app(app)
    migrate.init_app(app, db, render_as_batch=True)
    limiter.init_app(app)
    csrf.init_app(app)

    logging.basicConfig(level=logging.INFO)
    app.logger.setLevel(logging.INFO)

    from app.api.v1 import api_v1_bp
    from app.dashboard import dashboard_bp
    from app.dashboard.auth_routes import auth_bp
    from app.dashboard.api_routes import dashboard_api_bp
    from app.cli import register_cli

    app.register_blueprint(api_v1_bp, url_prefix="/api/v1")
    app.register_blueprint(dashboard_bp)
    app.register_blueprint(auth_bp)
    app.register_blueprint(dashboard_api_bp, url_prefix="/dashboard/api")
    register_cli(app)

    # Only the device-token-authenticated API is CSRF-exempt (no cookies involved there).
    # Everything the browser does with a session cookie (login, logout, pairing codes,
    # revoke) stays CSRF-protected.
    csrf.exempt(api_v1_bp)

    @app.after_request
    def security_headers(resp):
        resp.headers.setdefault("X-Content-Type-Options", "nosniff")
        resp.headers.setdefault("X-Frame-Options", "DENY")
        resp.headers.setdefault("Referrer-Policy", "same-origin")
        resp.headers.setdefault("Cache-Control", "no-store")
        if not request.path.startswith("/api/"):
            resp.headers.setdefault(
                "Content-Security-Policy",
                "default-src 'self'; "
                "script-src 'self' https://maps.googleapis.com; "
                "style-src 'self' 'unsafe-inline' https://fonts.googleapis.com; "
                "img-src 'self' data: https://maps.gstatic.com https://*.googleapis.com https://*.ggpht.com https://*.google.com; "
                "connect-src 'self' https://maps.googleapis.com https://*.googleapis.com; "
                "font-src 'self' https://fonts.gstatic.com; frame-ancestors 'none'; base-uri 'self'; form-action 'self'",
            )
        return resp

    def _wants_json():
        return request.path.startswith("/api/") or request.path.startswith("/dashboard/api/")

    def _error(status, code, message):
        if _wants_json():
            return jsonify({"error": code, "message": message}), status
        page = ("<!doctype html><title>{{ s }}</title><body style='font-family:sans-serif;max-width:32rem;margin:3rem auto'>"
                "<h1>{{ s }}</h1><p>{{ m }}</p><p><a href='/'>Back to the dashboard</a></p>")
        return render_template_string(page, s=status, m=message), status

    @app.errorhandler(400)
    def bad_request(e):
        return _error(400, "bad_request", str(getattr(e, "description", e)))

    @app.errorhandler(CSRFError)
    def csrf_error(e):
        return _error(400, "csrf_failed", "Your session expired. Reload the page and try again.")

    @app.errorhandler(401)
    def unauthorized(e):
        return _error(401, "unauthorized", "Authentication required")

    @app.errorhandler(403)
    def forbidden(e):
        return _error(403, "forbidden", "Access denied")

    @app.errorhandler(404)
    def not_found(e):
        return _error(404, "not_found", "Resource not found")

    @app.errorhandler(413)
    def too_large(e):
        return _error(413, "payload_too_large", "Request body too large")

    @app.errorhandler(429)
    def rate_limited(e):
        return _error(429, "rate_limited", "Too many requests - please wait and retry")

    @app.errorhandler(500)
    def internal_error(e):
        app.logger.exception("Internal server error")
        return _error(500, "internal_error", "An unexpected error occurred")

    # Schema is managed exclusively by Flask-Migrate / Alembic (flask db upgrade).
    # Do NOT call db.create_all() here - it bypasses migration versioning.
    app.config.setdefault("MAX_CONTENT_LENGTH", 8 * 1024 * 1024)
    return app
