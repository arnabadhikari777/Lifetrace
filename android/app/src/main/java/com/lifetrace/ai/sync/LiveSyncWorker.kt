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
 * Deferred catch-up for the "last known location": enqueued (network-constrained) when a live
 * push could not be completed. The regular ~90 s live updates come from the foreground service.
 */
@HiltWorker
class LiveSyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val syncRepository: SyncRepository,
    private val statusStore: TrackingStatusStore
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = try {
        val status = statusStore.state.value.status.name
        syncRepository.pushLiveLocation(status)
        syncRepository.syncAllPending(maxBatches = 2, trackingStatus = status)
        Result.success()
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        if (runAttemptCount >= 5) Result.success() else Result.retry()
    }
}
