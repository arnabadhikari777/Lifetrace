package com.lifetrace.ai.sync

import android.content.Context
import com.lifetrace.ai.data.repository.LivePushResult
import com.lifetrace.ai.data.repository.SyncRepository
import com.lifetrace.ai.location.status.TrackingStatusStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Glue between the tracking lifecycle and the sync machinery. Nothing here ever blocks GPS
 * recording: callers run it on their own coroutine, and every failure is swallowed into the
 * persisted sync status.
 */
@Singleton
class SyncCoordinator @Inject constructor(
    @ApplicationContext private val context: Context,
    private val syncRepository: SyncRepository,
    private val connectivityMonitor: ConnectivityMonitor,
    private val statusStore: TrackingStatusStore
) {
    @Volatile private var lastFlushAtMs = 0L

    fun startPeriodicHistoricalSync() = SyncScheduler.scheduleHistoricalSync(context)

    /** Tracking started / app opened / boot: make sure history upload is scheduled and kicked off. */
    fun onTrackingStarted() {
        SyncScheduler.scheduleHistoricalSync(context)
        SyncScheduler.enqueueHistoricalNow(context)
    }

    suspend fun onConnectivityRestored() {
        SyncScheduler.enqueueHistoricalNow(context)
        pushLiveIfOnline()
    }

    /**
     * Pushes the latest good fix when online. If offline or the push fails, schedules a deferred
     * catch-up instead of retrying in a tight loop. Opportunistically flushes a small part of the
     * backlog (at most every 5 minutes) so history catches up while tracking is running.
     * @return true if a live location was actually sent.
     */
    suspend fun pushLiveIfOnline(): Boolean {
        if (!connectivityMonitor.isOnline()) return false
        return try {
            val result = syncRepository.pushLiveLocation(statusStore.state.value.status.name)
            if (result == LivePushResult.PUSHED) maybeFlushBacklog()
            result == LivePushResult.PUSHED
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            SyncScheduler.enqueueLiveCatchUp(context)
            false
        }
    }

    suspend fun flushPendingGps() {
        if (connectivityMonitor.isOnline()) {
            try { syncRepository.syncAllPending(maxBatches = 3, trackingStatus = statusStore.state.value.status.name) }
            catch (e: CancellationException) { throw e } catch (_: Exception) { }
        }
    }

    private suspend fun maybeFlushBacklog() {
        val now = System.currentTimeMillis()
        if (now - lastFlushAtMs < FLUSH_INTERVAL_MS) return
        lastFlushAtMs = now
        if (syncRepository.countPending() > 0) flushPendingGps()
    }

    private companion object {
        const val FLUSH_INTERVAL_MS = 5 * 60_000L
    }
}
