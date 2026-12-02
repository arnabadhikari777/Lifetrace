package com.lifetrace.ai.data.local.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Explicit, additive-only migrations. No DROP / DELETE on history tables, ever.
 * Destructive fallback is deliberately NOT enabled anywhere.
 */
object Migrations {

    /** v1 -> v2: quality/association columns, per-record sync flags, place_visits table, indexes. */
    val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // gps_records
            db.execSQL("ALTER TABLE gps_records ADD COLUMN qualityFlag TEXT NOT NULL DEFAULT 'GOOD'")
            db.execSQL("ALTER TABLE gps_records ADD COLUMN movementType TEXT")
            db.execSQL("ALTER TABLE gps_records ADD COLUMN sessionId TEXT")
            db.execSQL("ALTER TABLE gps_records ADD COLUMN visitId TEXT")
            db.execSQL("ALTER TABLE gps_records ADD COLUMN tzOffsetMinutes INTEGER")
            db.execSQL("ALTER TABLE gps_records ADD COLUMN syncFailCount INTEGER NOT NULL DEFAULT 0")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_gps_records_synced_gpsTimestamp ON gps_records (synced, gpsTimestamp)")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_gps_records_sessionId ON gps_records (sessionId)")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_gps_records_visitId ON gps_records (visitId)")

            // visited_places
            db.execSQL("ALTER TABLE visited_places ADD COLUMN synced INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE visited_places ADD COLUMN syncFailCount INTEGER NOT NULL DEFAULT 0")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_visited_places_synced ON visited_places (synced)")

            // travel_sessions
            db.execSQL("ALTER TABLE travel_sessions ADD COLUMN synced INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE travel_sessions ADD COLUMN syncFailCount INTEGER NOT NULL DEFAULT 0")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_travel_sessions_synced ON travel_sessions (synced)")

            // place_visits (new)
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS place_visits (" +
                    "id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "visitId TEXT NOT NULL, " +
                    "placeId TEXT NOT NULL, " +
                    "latitude REAL NOT NULL, " +
                    "longitude REAL NOT NULL, " +
                    "arrivalTime INTEGER NOT NULL, " +
                    "lastSeenTime INTEGER NOT NULL, " +
                    "departureTime INTEGER, " +
                    "durationSeconds INTEGER NOT NULL DEFAULT 0, " +
                    "meanAccuracy REAL, " +
                    "pointCount INTEGER NOT NULL DEFAULT 0, " +
                    "isComplete INTEGER NOT NULL DEFAULT 0, " +
                    "synced INTEGER NOT NULL DEFAULT 0, " +
                    "syncFailCount INTEGER NOT NULL DEFAULT 0, " +
                    "createdAt INTEGER NOT NULL, " +
                    "updatedAt INTEGER NOT NULL)"
            )
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_place_visits_visitId ON place_visits (visitId)")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_place_visits_arrivalTime ON place_visits (arrivalTime)")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_place_visits_placeId ON place_visits (placeId)")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_place_visits_synced ON place_visits (synced)")
            db.execSQL("CREATE INDEX IF NOT EXISTS index_place_visits_isComplete ON place_visits (isComplete)")

            // routes: a stale duplicate-free index already exists on sessionId (v1).
        }
    }

    val ALL: Array<Migration> = arrayOf(MIGRATION_1_2)
}
