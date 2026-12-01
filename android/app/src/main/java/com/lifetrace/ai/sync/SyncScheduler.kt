package com.lifetrace.ai.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

/**
 * Schedules historical batch sync via WorkManager.
 *
 * Live location updates (1–2 min) are NOT handled here — WorkManager minimum
 * periodic interval is 15 minutes. Live sync is driven from LocationTrackingService
 * when a new point is persisted and connectivity is available.
 */
object SyncScheduler {
    private const val HISTORICAL_WORK = "lifetrace_historical_sync"

    fun scheduleHistoricalSync(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = PeriodicWorkRequestBuilder<HistoricalSyncWorker>(
            1, TimeUnit.HOURS
        )
            .setConstraints(constraints)
            .setBackoffCriteria(
                androidx.work.BackoffPolicy.EXPONENTIAL,
                15, TimeUnit.MINUTES
            )
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            HISTORICAL_WORK,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    fun cancelAll(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(HISTORICAL_WORK)
    }
}
