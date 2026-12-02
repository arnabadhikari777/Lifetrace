package com.lifetrace.ai.data

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import com.lifetrace.ai.data.local.database.LifeTraceDatabase
import com.lifetrace.ai.data.local.database.Migrations
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.File

/**
 * Builds a real v1 database file (DDL copied from the Phase-2 schema), inserts history, then lets
 * Room open it at v2 with MIGRATION_1_2 only (no destructive fallback). Room itself validates the
 * migrated schema against the v2 entities when opening. Instrumented; NOT executed in authoring env.
 */
class MigrationTest {
    private val name = "migration-test.db"

    private fun createV1(file: File) {
        val db = SQLiteDatabase.openOrCreateDatabase(file, null)
        db.execSQL("CREATE TABLE gps_records (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, recordId TEXT NOT NULL, latitude REAL NOT NULL, longitude REAL NOT NULL, accuracy REAL, speed REAL, altitude REAL, bearing REAL, batteryPercent INTEGER, provider TEXT, gpsTimestamp INTEGER NOT NULL, createdAt INTEGER NOT NULL, synced INTEGER NOT NULL, deviceId TEXT NOT NULL)")
        db.execSQL("CREATE UNIQUE INDEX index_gps_records_recordId ON gps_records (recordId)")
        db.execSQL("CREATE INDEX index_gps_records_gpsTimestamp ON gps_records (gpsTimestamp)")
        db.execSQL("CREATE INDEX index_gps_records_synced ON gps_records (synced)")
        db.execSQL("CREATE INDEX index_gps_records_gpsTimestamp_synced ON gps_records (gpsTimestamp, synced)")
        db.execSQL("CREATE TABLE visited_places (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, placeId TEXT NOT NULL, name TEXT NOT NULL, latitude REAL NOT NULL, longitude REAL NOT NULL, radiusMeters REAL NOT NULL, visitCount INTEGER NOT NULL, totalDurationSeconds INTEGER NOT NULL, firstVisitAt INTEGER, lastVisitAt INTEGER, isUserNamed INTEGER NOT NULL, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL)")
        db.execSQL("CREATE UNIQUE INDEX index_visited_places_placeId ON visited_places (placeId)")
        db.execSQL("CREATE TABLE travel_sessions (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, sessionId TEXT NOT NULL, startLatitude REAL, startLongitude REAL, endLatitude REAL, endLongitude REAL, startTime INTEGER NOT NULL, endTime INTEGER, durationSeconds INTEGER, distanceMeters REAL, movementType TEXT, pointCount INTEGER NOT NULL, isComplete INTEGER NOT NULL, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL)")
        db.execSQL("CREATE UNIQUE INDEX index_travel_sessions_sessionId ON travel_sessions (sessionId)")
        db.execSQL("CREATE INDEX index_travel_sessions_startTime ON travel_sessions (startTime)")
        db.execSQL("CREATE TABLE sync_state (`key` TEXT PRIMARY KEY NOT NULL, value TEXT NOT NULL, updatedAt INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE routes (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, sessionId TEXT NOT NULL, encodedPolyline TEXT, pointCount INTEGER NOT NULL, createdAt INTEGER NOT NULL)")
        db.execSQL("CREATE INDEX index_routes_sessionId ON routes (sessionId)")
        db.execSQL("INSERT INTO gps_records (recordId, latitude, longitude, gpsTimestamp, createdAt, synced, deviceId) VALUES ('a', 22.5, 88.3, 1700000000000, 1, 1, 'dev')")
        db.execSQL("INSERT INTO gps_records (recordId, latitude, longitude, gpsTimestamp, createdAt, synced, deviceId) VALUES ('b', 22.6, 88.4, 1700000010000, 2, 0, 'dev')")
        db.execSQL("INSERT INTO visited_places (placeId, name, latitude, longitude, radiusMeters, visitCount, totalDurationSeconds, isUserNamed, createdAt, updatedAt) VALUES ('p1', 'Home', 22.5, 88.3, 50, 3, 900, 0, 1, 1)")
        db.version = 1
        db.close()
    }

    @Test fun migration1to2_preservesAllHistory_andAddsDefaults() = runBlocking {
        val ctx = TestSupport.context
        val file = ctx.getDatabasePath(name)
        file.parentFile?.mkdirs(); file.delete()
        createV1(file)

        val room = Room.databaseBuilder(ctx, LifeTraceDatabase::class.java, name)
            .addMigrations(*Migrations.ALL)      // deliberately NO fallbackToDestructiveMigration
            .build()
        try {
            val dao = room.gpsRecordDao()
            assertEquals(2L, dao.count())
            val a = dao.getByRecordId("a")!!
            assertEquals(1_700_000_000_000L, a.gpsTimestamp)      // timestamp untouched
            assertEquals(true, a.synced)                          // sync state untouched
            assertEquals("GOOD", a.qualityFlag)                   // new column default
            assertEquals(0, a.syncFailCount)
            assertEquals(1, room.visitedPlaceDao().getAll().size)
            assertEquals(3, room.visitedPlaceDao().getByPlaceId("p1")!!.visitCount)
            assertFalse(room.visitedPlaceDao().getByPlaceId("p1")!!.synced)   // never synced before -> pending
            assertEquals(0L, room.placeVisitDao().count())        // new table exists and is usable
        } finally {
            room.close(); file.delete()
        }
    }
}
