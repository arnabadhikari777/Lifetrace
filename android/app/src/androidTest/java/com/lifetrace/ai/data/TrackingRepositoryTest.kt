package com.lifetrace.ai.data

import com.lifetrace.ai.data.local.database.LifeTraceDatabase
import com.lifetrace.ai.data.repository.RecordResult
import com.lifetrace.ai.data.repository.TrackingRepository
import com.lifetrace.ai.security.DeviceCredentialStore
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * Instrumented (needs an emulator/device). Uses a real in-memory Room database and NO network
 * objects at all, which is exactly the point: recording must work offline.
 * NOT executed in the authoring environment (no Android SDK).
 */
class TrackingRepositoryTest {
    private lateinit var db: LifeTraceDatabase
    private lateinit var creds: DeviceCredentialStore
    private lateinit var repo: TrackingRepository

    @Before fun setUp() {
        db = TestSupport.inMemoryDb(); creds = TestSupport.credentials(); repo = TestSupport.trackingRepo(db, creds)
    }
    @After fun tearDown() { db.close() }

    @Test fun offlineRecording_persistsFixLocally_unsynced() = runBlocking {
        val r = repo.recordLocation(TestSupport.fix(0))
        assertTrue(r is RecordResult.Stored)
        val rows = db.gpsRecordDao().getBetween(0, Long.MAX_VALUE)
        assertEquals(1, rows.size)
        assertEquals(false, rows[0].synced)
        assertEquals(TestSupport.T0, rows[0].gpsTimestamp)   // original device time preserved
    }

    @Test fun duplicateFix_isNotStoredTwice() = runBlocking {
        repo.recordLocation(TestSupport.fix(0))
        val second = repo.recordLocation(TestSupport.fix(0))
        assertEquals(RecordResult.Duplicate, second)
        assertEquals(1L, db.gpsRecordDao().count())
    }

    @Test fun staying_createsOnePlaceAndOneOpenVisit_thenCloseOnStopCompletesIt() = runBlocking {
        for (i in 0..70) repo.recordLocation(TestSupport.fix(i * 10L))      // ~12 minutes, stationary
        assertEquals(1L, db.placeVisitDao().count())
        assertEquals(1L, db.visitedPlaceDao().count())
        val open = db.placeVisitDao().getOpenVisit()
        assertTrue(open != null && !open.isComplete)
        repo.closeOpenOnStop()
        assertNull(db.placeVisitDao().getOpenVisit())
        val v = db.placeVisitDao().getOverlapping(0, Long.MAX_VALUE).single()
        assertTrue(v.isComplete && v.departureTime != null && v.durationSeconds >= 600)
        assertEquals(1, db.visitedPlaceDao().getAll().single().visitCount)
    }

    @Test fun repeatedStationaryReadings_areCoalesced() = runBlocking {
        for (i in 0..120) repo.recordLocation(TestSupport.fix(i * 10L))      // 20 minutes
        assertTrue(db.gpsRecordDao().count() < 100)
    }

    @Test fun processRestart_continuesTheSameOpenVisit() = runBlocking {
        for (i in 0..60) repo.recordLocation(TestSupport.fix(i * 10L))
        val before = db.placeVisitDao().getOpenVisit()!!
        val repo2 = TestSupport.trackingRepo(db, creds)                   // new process: fresh engine
        repo2.prepare()
        repo2.recordLocation(TestSupport.fix(61 * 10L))
        val after = db.placeVisitDao().getOpenVisit()!!
        assertEquals(before.visitId, after.visitId)
        assertEquals(1L, db.placeVisitDao().count())
    }

    @Test fun driving_createsTravelSession_withRoute() = runBlocking {
        for (i in 0..60) repo.recordLocation(TestSupport.fix(i * 10L))                         // stay
        for (i in 1..30) repo.recordLocation(TestSupport.fix(600L + i * 10L, i * 120.0, 12f))  // drive north
        for (i in 1..90) repo.recordLocation(TestSupport.fix(900L + i * 10L, 3600.0, 0f))      // park
        val s = db.travelSessionDao().getOverlapping(0, Long.MAX_VALUE)
        assertEquals(1, s.size)
        assertTrue(s[0].isComplete)
        assertEquals("vehicle", s[0].movementType)
        assertTrue(db.routeDao().getBySessionId(s[0].sessionId) != null)
    }
}
