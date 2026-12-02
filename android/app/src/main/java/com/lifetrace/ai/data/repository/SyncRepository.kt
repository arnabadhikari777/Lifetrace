package com.lifetrace.ai.data.repository

import com.lifetrace.ai.core.constants.AppConstants
import com.lifetrace.ai.data.local.dao.GpsRecordDao
import com.lifetrace.ai.data.local.dao.PlaceVisitDao
import com.lifetrace.ai.data.local.dao.SyncStateDao
import com.lifetrace.ai.data.local.dao.TravelSessionDao
import com.lifetrace.ai.data.local.dao.VisitedPlaceDao
import com.lifetrace.ai.data.local.entity.SyncStateEntity
import com.lifetrace.ai.data.remote.api.LifeTraceApiService
import com.lifetrace.ai.data.remote.dto.GpsBatchRequest
import com.lifetrace.ai.data.remote.dto.HeartbeatRequest
import com.lifetrace.ai.data.remote.dto.PlaceBatchRequest
import com.lifetrace.ai.data.remote.dto.SessionBatchRequest
import com.lifetrace.ai.data.remote.dto.SyncErrorDto
import com.lifetrace.ai.data.remote.dto.VisitBatchRequest
import com.lifetrace.ai.data.remote.dto.toDto
import com.lifetrace.ai.data.remote.dto.toLiveRequest
import com.lifetrace.ai.security.DeviceCredentialStore
import com.lifetrace.ai.sync.SyncAck
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.HttpException
import javax.inject.Inject
import javax.inject.Singleton

object SyncKeys {
    const val LAST_ATTEMPT_AT = "last_sync_attempt_at"
    const val LAST_SUCCESS_AT = "last_sync_success_at"
    const val LAST_ERROR = "last_sync_error"
    const val LAST_LIVE_PUSH_AT = "last_live_push_at"
    const val LAST_LIVE_RECORD_ID = "last_live_record_id"
}

data class SyncReport(
    val gps: Int = 0,
    val places: Int = 0,
    val visits: Int = 0,
    val sessions: Int = 0,
    val remaining: Long = 0,
    val error: String? = null,
    val notPaired: Boolean = false,
    val authError: Boolean = false
) {
    val ok: Boolean get() = error == null && !notPaired
    val uploaded: Int get() = gps + places + visits + sessions
}

enum class LivePushResult { PUSHED, NOTHING_NEW, NO_FIX, NOT_PAIRED }

/**
 * Local-first synchronisation. The phone database stays the source of truth.
 *
 *  - A record is marked synced ONLY if the server explicitly lists its id in `accepted_ids`
 *    (see SyncAck). Anything else stays pending and is retried.
 *  - Mutable rows (places, visits, sessions) are only flagged synced if they were not changed
 *    while the upload was in flight.
 *  - Records the server keeps rejecting are parked after SYNC_MAX_FAIL_COUNT attempts so
 *    they cannot starve newer records; they are never deleted.
 *  - Server uploads are idempotent (stable ids), so retrying is always safe.
 */
@Singleton
class SyncRepository @Inject constructor(
    private val gpsDao: GpsRecordDao,
    private val placeDao: VisitedPlaceDao,
    private val visitDao: PlaceVisitDao,
    private val sessionDao: TravelSessionDao,
    private val syncStateDao: SyncStateDao,
    private val api: LifeTraceApiService,
    private val credentialStore: DeviceCredentialStore
) {
    private val runMutex = Mutex()
    private val maxFail = AppConstants.SYNC_MAX_FAIL_COUNT

    /** Uploads everything pending, in batches. Safe to call from any worker/service; runs serially. */
    suspend fun syncAllPending(
        maxBatches: Int = AppConstants.SYNC_MAX_BATCHES_PER_RUN,
        trackingStatus: String? = null,
        now: () -> Long = System::currentTimeMillis
    ): SyncReport = runMutex.withLock {
        if (credentialStore.getToken().isNullOrBlank()) {
            saveState(SyncKeys.LAST_ERROR, "Device is not paired - records are kept on the phone", now())
            return@withLock SyncReport(remaining = countPending(), notPaired = true)
        }
        saveState(SyncKeys.LAST_ATTEMPT_AT, now().toString(), now())

        var gps = 0; var places = 0; var visits = 0; var sessions = 0
        var contacted = false
        var error: String? = null
        var auth = false
        try {
            places = drain(maxBatches) { uploadPlacesBatch() }.also { if (it >= 0) contacted = true }.coerceAtLeast(0)
            gps = drain(maxBatches) { uploadGpsBatch() }.also { if (it >= 0) contacted = true }.coerceAtLeast(0)
            visits = drain(maxBatches) { uploadVisitsBatch() }.also { if (it >= 0) contacted = true }.coerceAtLeast(0)
            sessions = drain(maxBatches) { uploadSessionsBatch() }.also { if (it >= 0) contacted = true }.coerceAtLeast(0)
            if (!contacted) {
                // Nothing to upload: a heartbeat confirms the server is reachable and reports status.
                api.heartbeat(HeartbeatRequest(trackingStatus, countPending()))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            auth = e.code() == 401 || e.code() == 403
            error = if (auth) "Server rejected the device token (re-pair this phone)" else "Server error ${e.code()}"
        } catch (e: Exception) {
            error = "Server unreachable (${e.javaClass.simpleName})"
        }
        val remaining = countPending()
        if (error == null) {
            saveState(SyncKeys.LAST_SUCCESS_AT, now().toString(), now())
            saveState(SyncKeys.LAST_ERROR, "", now())
        } else {
            saveState(SyncKeys.LAST_ERROR, error, now())
        }
        SyncReport(gps, places, visits, sessions, remaining, error, authError = auth)
    }

    /** Runs [batch] until nothing is left, nothing was confirmed, or the cap is hit. -1 => no request made. */
    private suspend fun drain(maxBatches: Int, batch: suspend () -> BatchResult): Int {
        var total = 0
        var requested = false
        repeat(maxBatches) {
            val r = batch()
            if (r.sent == 0) return if (requested) total else -1
            requested = true
            total += r.confirmed
            if (r.confirmed == 0) return total
        }
        return total
    }

    private data class BatchResult(val sent: Int, val confirmed: Int)

    private suspend fun uploadGpsBatch(limit: Int = AppConstants.SYNC_BATCH_SIZE): BatchResult {
        val pending = gpsDao.getUnsynced(limit, maxFail)
        if (pending.isEmpty()) return BatchResult(0, 0)
        val response = api.syncGps(GpsBatchRequest(pending.map { it.toDto() }))
        val ack = SyncAck.process(pending.map { it.recordId }, response.accepted_ids, errorIds(response.errors))
        if (ack.confirmedIds.isNotEmpty()) gpsDao.markSynced(ack.confirmedIds)
        if (ack.failedIds.isNotEmpty()) gpsDao.incrementFailCount(ack.failedIds)
        return BatchResult(pending.size, ack.confirmedIds.size)
    }

    private suspend fun uploadPlacesBatch(): BatchResult {
        val pending = placeDao.getUnsynced(AppConstants.SYNC_BATCH_SIZE, maxFail)
        if (pending.isEmpty()) return BatchResult(0, 0)
        val response = api.syncPlaces(PlaceBatchRequest(pending.map { it.toDto() }))
        val ack = SyncAck.process(pending.map { it.placeId }, response.accepted_ids, errorIds(response.errors))
        val byId = pending.associateBy { it.placeId }
        ack.confirmedIds.forEach { id -> byId[id]?.let { placeDao.markSyncedIfUnchanged(id, it.updatedAt) } }
        if (ack.failedIds.isNotEmpty()) placeDao.incrementFailCount(ack.failedIds)
        return BatchResult(pending.size, ack.confirmedIds.size)
    }

    private suspend fun uploadVisitsBatch(): BatchResult {
        val pending = visitDao.getUnsynced(AppConstants.SYNC_BATCH_SIZE, maxFail)
        if (pending.isEmpty()) return BatchResult(0, 0)
        val response = api.syncVisits(VisitBatchRequest(pending.map { it.toDto() }))
        val ack = SyncAck.process(pending.map { it.visitId }, response.accepted_ids, errorIds(response.errors))
        val byId = pending.associateBy { it.visitId }
        ack.confirmedIds.forEach { id -> byId[id]?.let { visitDao.markSyncedIfUnchanged(id, it.updatedAt) } }
        if (ack.failedIds.isNotEmpty()) visitDao.incrementFailCount(ack.failedIds)
        return BatchResult(pending.size, ack.confirmedIds.size)
    }

    private suspend fun uploadSessionsBatch(): BatchResult {
        val pending = sessionDao.getUnsynced(AppConstants.SYNC_BATCH_SIZE, maxFail)
        if (pending.isEmpty()) return BatchResult(0, 0)
        val response = api.syncSessions(SessionBatchRequest(pending.map { it.toDto() }))
        val ack = SyncAck.process(pending.map { it.sessionId }, response.accepted_ids, errorIds(response.errors))
        val byId = pending.associateBy { it.sessionId }
        ack.confirmedIds.forEach { id -> byId[id]?.let { sessionDao.markSyncedIfUnchanged(id, it.updatedAt) } }
        if (ack.failedIds.isNotEmpty()) sessionDao.incrementFailCount(ack.failedIds)
        return BatchResult(pending.size, ack.confirmedIds.size)
    }

    /**
     * Pushes the latest *good* fix as the server's "last known location". Skips the request if that
     * exact fix was already pushed. Throws on network/server errors (callers decide about retry).
     */
    suspend fun pushLiveLocation(trackingStatus: String? = null, now: () -> Long = System::currentTimeMillis): LivePushResult {
        if (credentialStore.getToken().isNullOrBlank()) return LivePushResult.NOT_PAIRED
        val latest = gpsDao.getLatestGood() ?: return LivePushResult.NO_FIX
        if (syncStateDao.get(SyncKeys.LAST_LIVE_RECORD_ID)?.value == latest.recordId) return LivePushResult.NOTHING_NEW
        api.postLiveLocation(latest.toLiveRequest(trackingStatus, countPending()))
        saveState(SyncKeys.LAST_LIVE_RECORD_ID, latest.recordId, now())
        saveState(SyncKeys.LAST_LIVE_PUSH_AT, now().toString(), now())
        saveState(SyncKeys.LAST_SUCCESS_AT, now().toString(), now())
        saveState(SyncKeys.LAST_ERROR, "", now())
        return LivePushResult.PUSHED
    }

    /** User pressed "retry": give parked records another chance. */
    suspend fun resetParkedRecords() {
        gpsDao.resetFailCounts(); placeDao.resetFailCounts(); visitDao.resetFailCounts(); sessionDao.resetFailCounts()
    }

    suspend fun countPending(): Long =
        gpsDao.countUnsynced() + placeDao.countUnsynced() + visitDao.countUnsynced() + sessionDao.countUnsynced()

    suspend fun uploadPendingGps(limit: Int = AppConstants.SYNC_BATCH_SIZE): Int = uploadGpsBatch(limit).confirmed

    private fun errorIds(errors: List<SyncErrorDto>?): List<String> = errors.orEmpty().mapNotNull { it.id }

    private suspend fun saveState(key: String, value: String, now: Long) =
        syncStateDao.upsert(SyncStateEntity(key = key, value = value, updatedAt = now))
}
