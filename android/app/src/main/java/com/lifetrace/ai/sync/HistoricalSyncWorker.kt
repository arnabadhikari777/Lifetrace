package com.lifetrace.ai.sync

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.lifetrace.ai.data.repository.SyncRepository
import com.lifetrace.ai.location.status.TrackingStatusStore
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * Uploads places, GPS, visits and sessions in batches until nothing is pending (bounded per run).
 * All "what counts as synced" logic lives in SyncRepository / SyncAck.
 */
@HiltWorker
class HistoricalSyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val syncRepository: SyncRepository,
    private val statusStore: TrackingStatusStore
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val report = syncRepository.syncAllPending(trackingStatus = statusStore.state.value.status.name)
        return when {
            // Not paired yet: nothing useful to retry; data stays safely in Room.
            report.notPaired -> Result.success()
            report.error != null ->
                if (report.authError || runAttemptCount >= MAX_ATTEMPTS) Result.success() else Result.retry()
            report.remaining > 0 && report.uploaded > 0 -> {
                // More than one run's worth of history: chain another run.
                SyncScheduler.enqueueHistoricalNow(applicationContext)
                Result.success()
            }
            else -> Result.success()
        }
    }

    private companion object {
        const val MAX_ATTEMPTS = 8
    }
}
