package com.lifetrace.ai.data

import com.lifetrace.ai.data.local.database.LifeTraceDatabase
import com.lifetrace.ai.data.local.entity.GpsRecordEntity
import com.lifetrace.ai.data.remote.api.LifeTraceApiService
import com.lifetrace.ai.data.remote.dto.*
import com.lifetrace.ai.data.repository.SyncRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException

/** Instrumented (real in-memory Room, fake API). NOT executed in the authoring environment. */
class SyncRepositoryTest {
    private lateinit var db: LifeTraceDatabase

    private class FakeApi : LifeTraceApiService {
        var failWith: Exception? = null
        var acceptOnly: Set<String>? = null         // null = accept all
        var rejectIds: Set<String> = emptySet()
        var omitAcceptedIds = false
        var gpsCalls = 0
        override suspend fun pairDevice(body: DevicePairRequest) = throw NotImplementedError()
        override suspend fun heartbeat(body: HeartbeatRequest): Map<String, Any> = failWith?.let { throw it } ?: mapOf("ok" to true)
        override suspend fun postLiveLocation(body: LiveLocationRequest): Map<String, Any> = failWith?.let { throw it } ?: mapOf("ok" to true)
        override suspend fun syncGps(body: GpsBatchRequest): GpsBatchResponse {
            gpsCalls++
            failWith?.let { throw it }
            val ids = body.records.map { it.record_id }
            val accepted = ids.filter { it !in rejectIds && (acceptOnly == null || it in acceptOnly!!) }
            return GpsBatchResponse(
                inserted = accepted.size, skipped = 0,
                accepted_ids = if (omitAcceptedIds) null else accepted,
                errors = rejectIds.filter { it in ids }.map { SyncErrorDto(it, "invalid") }
            )
        }
        override suspend fun syncPlaces(body: PlaceBatchRequest) = SyncBatchResponse(accepted_ids = body.places.map { it.place_id })
        override suspend fun syncVisits(body: VisitBatchRequest) = SyncBatchResponse(accepted_ids = body.visits.map { it.visit_id })
        override suspend fun syncSessions(body: SessionBatchRequest) = SyncBatchResponse(accepted_ids = body.sessions.map { it.session_id })
        override suspend fun aiChat(body: AiChatRequest) = throw NotImplementedError()
    }

    @Before fun setUp() { db = TestSupport.inMemoryDb() }
    @After fun tearDown() { db.close() }

    private suspend fun seed(n: Int) {
        for (i in 0 until n) db.gpsRecordDao().insert(
            GpsRecordEntity(recordId = "r$i", latitude = 22.5, longitude = 88.3, gpsTimestamp = 1_700_000_000_000L + i * 1000,
                createdAt = 1, deviceId = "d")
        )
    }

    private fun repo(api: FakeApi, paired: Boolean = true) = SyncRepository(
        db.gpsRecordDao(), db.visitedPlaceDao(), db.placeVisitDao(), db.travelSessionDao(),
        db.syncStateDao(), api, TestSupport.credentials(paired)
    )

    @Test fun partialBatchSuccess_marksOnlyConfirmedRecords() = runBlocking {
        seed(4)
        val api = FakeApi().apply { acceptOnly = setOf("r0", "r2") }
        repo(api).syncAllPending()
        val pendingIds = db.gpsRecordDao().getUnsynced(100, 5).map { it.recordId }.toSet()
        assertEquals(setOf("r1", "r3"), pendingIds)
    }

    @Test fun serverDown_keepsEverythingPending_thenRetrySucceeds() = runBlocking {
        seed(3)
        val api = FakeApi().apply { failWith = IOException("offline") }
        val r1 = repo(api).syncAllPending()
        assertTrue(r1.error != null)
        assertEquals(3L, db.gpsRecordDao().countUnsynced())
        api.failWith = null
        val r2 = repo(api).syncAllPending()
        assertTrue(r2.ok)
        assertEquals(0L, db.gpsRecordDao().countUnsynced())
    }

    @Test fun responseWithoutAcceptedIds_confirmsNothing() = runBlocking {
        seed(2)
        val api = FakeApi().apply { omitAcceptedIds = true }
        repo(api).syncAllPending()
        assertEquals(2L, db.gpsRecordDao().countUnsynced())
    }

    @Test fun repeatedlyRejectedRecord_isParked_notDeleted_andDoesNotBlockOthers() = runBlocking {
        seed(3)
        val api = FakeApi().apply { rejectIds = setOf("r0") }
        repeat(6) { repo(api).syncAllPending() }
        assertEquals(1L, db.gpsRecordDao().countUnsynced())     // r0 still exists locally
        assertEquals(1L, db.gpsRecordDao().countParked(5))
        assertEquals(3L, db.gpsRecordDao().count())
    }

    @Test fun notPaired_makesNoNetworkCall_andKeepsData() = runBlocking {
        seed(2)
        val api = FakeApi()
        val r = repo(api, paired = false).syncAllPending()
        assertTrue(r.notPaired)
        assertEquals(0, api.gpsCalls)
        assertEquals(2L, db.gpsRecordDao().countUnsynced())
    }
}
