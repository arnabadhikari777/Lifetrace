"""Phase 3: device status fields, visit details, missing indexes.

Additive only (no data is dropped or rewritten). Safe to run on SQLite and MySQL; each step
checks what already exists so the migration is repeatable.

Revision ID: 002
Revises: 001
"""
from alembic import op
import sqlalchemy as sa

revision = "002"
down_revision = "001"
branch_labels = None
depends_on = None


def _columns(table):
    return {c["name"] for c in sa.inspect(op.get_bind()).get_columns(table)}


def _indexes(table):
    return {i["name"]: i for i in sa.inspect(op.get_bind()).get_indexes(table)}


def _add_column(table, column):
    if column.name not in _columns(table):
        op.add_column(table, column)


def _ensure_index(name, table, cols, unique=False):
    existing = _indexes(table).get(name)
    if existing is not None:
        if bool(existing.get("unique")) == unique:
            return
        op.drop_index(name, table_name=table)
    op.create_index(name, table, cols, unique=unique)


def upgrade():
    # --- devices: what the PHONE reports + last accepted sync ---
    _add_column("devices", sa.Column("tracking_status", sa.String(32), nullable=True))
    _add_column("devices", sa.Column("tracking_status_at", sa.DateTime(timezone=True), nullable=True))
    _add_column("devices", sa.Column("pending_records", sa.Integer(), nullable=True))
    _add_column("devices", sa.Column("last_sync_at", sa.DateTime(timezone=True), nullable=True))

    # --- place_visits: details the phone now uploads ---
    _add_column("place_visits", sa.Column("last_seen_time", sa.DateTime(timezone=True), nullable=True))
    _add_column("place_visits", sa.Column("latitude", sa.Float(), nullable=True))
    _add_column("place_visits", sa.Column("longitude", sa.Float(), nullable=True))
    _add_column("place_visits", sa.Column("mean_accuracy", sa.Float(), nullable=True))
    _add_column("place_visits", sa.Column("point_count", sa.Integer(), nullable=True))

    # --- indexes the models declare but migration 001 never created ---
    _ensure_index("ix_devices_device_id", "devices", ["device_id"], unique=True)
    _ensure_index("ix_device_tokens_device_id", "device_tokens", ["device_id"])
    _ensure_index("ix_device_tokens_token_hash", "device_tokens", ["token_hash"], unique=True)
    _ensure_index("ix_gps_records_device_id", "gps_records", ["device_id"])
    _ensure_index("ix_gps_timestamp", "gps_records", ["gps_timestamp"])
    _ensure_index("ix_pairing_codes_code", "pairing_codes", ["code"], unique=True)
    _ensure_index("ix_visit_place_arrival", "place_visits", ["place_id", "arrival_time"])
    _ensure_index("ix_visit_device", "place_visits", ["device_id"])
    _ensure_index("ix_session_device_start", "travel_sessions", ["device_id", "start_time"])
    _ensure_index("ix_travel_sessions_device_id", "travel_sessions", ["device_id"])
    _ensure_index("ix_place_device", "visited_places", ["device_id"])


def downgrade():
    # Indexes are harmless; only the added columns are removed (batch mode for SQLite).
    with op.batch_alter_table("place_visits") as b:
        for c in ("point_count", "mean_accuracy", "longitude", "latitude", "last_seen_time"):
            if c in _columns("place_visits"):
                b.drop_column(c)
    with op.batch_alter_table("devices") as b:
        for c in ("last_sync_at", "pending_records", "tracking_status_at", "tracking_status"):
            if c in _columns("devices"):
                b.drop_column(c)
