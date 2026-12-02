"""Migrations: run from scratch, no drift from the models, repeatable, data-preserving."""
import os
import sqlite3

from alembic.autogenerate import compare_metadata
from alembic.migration import MigrationContext
from flask_migrate import downgrade, upgrade

from app.extensions import db
from tests.conftest import MIGRATIONS, make_app


def test_upgrade_head_matches_models(tmp_path):
    app = make_app(tmp_path)
    with app.app_context():
        with db.engine.connect() as conn:
            diffs = compare_metadata(MigrationContext.configure(conn, opts={"compare_type": True}), db.metadata)
        assert diffs == [], diffs


def test_upgrade_is_repeatable(tmp_path):
    app = make_app(tmp_path)
    with app.app_context():
        upgrade(directory=MIGRATIONS)       # second run is a no-op
        upgrade(directory=MIGRATIONS)


def test_migration_002_preserves_existing_rows(tmp_path):
    app = make_app(tmp_path)
    path = f"{tmp_path}/test.db"
    with app.app_context():
        downgrade(directory=MIGRATIONS, revision="001")
    con = sqlite3.connect(path)
    con.execute("INSERT INTO devices (device_id, registered_at, status, created_at, updated_at) "
                "VALUES ('legacy-device-1', '2026-01-01 00:00:00', 'active', '2026-01-01 00:00:00', '2026-01-01 00:00:00')")
    con.execute("INSERT INTO gps_records (record_id, device_id, latitude, longitude, gps_timestamp, server_received_at, created_at) "
                "VALUES ('legacy-1', 1, 1.0, 2.0, '2026-01-01 00:00:00', '2026-01-01 00:00:00', '2026-01-01 00:00:00')")
    con.commit(); con.close()
    with app.app_context():
        upgrade(directory=MIGRATIONS)
    con = sqlite3.connect(path)
    assert con.execute("SELECT COUNT(*) FROM gps_records WHERE record_id='legacy-1'").fetchone()[0] == 1
    assert con.execute("SELECT device_id FROM devices").fetchone()[0] == "legacy-device-1"
    cols = [r[1] for r in con.execute("PRAGMA table_info(devices)")]
    assert "tracking_status" in cols and "last_sync_at" in cols
    con.close()
