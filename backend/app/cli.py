"""Owner CLI commands (run from the backend folder, e.g. on a PythonAnywhere console)."""
import click
from flask import current_app

from app.extensions import db
from app.models.dashboard_user import DashboardUser
from app.security.password_hashing import hash_password

MIN_PASSWORD_LENGTH = 12


def register_cli(app):
    @app.cli.command("create-admin")
    @click.option("--username", default="admin", show_default=True)
    @click.password_option(confirmation_prompt=True, help="Dashboard password (min 12 characters)")
    def create_admin(username, password):
        """Create or update the single dashboard owner account."""
        if len(password) < MIN_PASSWORD_LENGTH:
            raise click.ClickException(f"Password must be at least {MIN_PASSWORD_LENGTH} characters.")
        user = DashboardUser.query.filter_by(username=username).first()
        if user is None:
            db.session.add(DashboardUser(username=username, password_hash=hash_password(password)))
            click.echo(f"Created dashboard user '{username}'.")
        else:
            user.password_hash = hash_password(password)
            user.is_active = True
            click.echo(f"Updated password for '{username}'.")
        db.session.commit()

    @app.cli.command("hash-password")
    @click.password_option(confirmation_prompt=True)
    def hash_password_cmd(password):
        """Print an argon2 hash for DASHBOARD_ADMIN_PASSWORD_HASH."""
        click.echo(hash_password(password))
