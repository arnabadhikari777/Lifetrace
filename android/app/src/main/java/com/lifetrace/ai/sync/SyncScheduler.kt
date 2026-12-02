package com.lifetrace.ai.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

/**
 * WorkManager = reliable, deferred, network-constrained uploads of history.
 * It is NOT used for the ~90 s live updates: periodic work cannot go below 15 minutes and is
 * imprecise. Live updates are driven by the foreground service (LiveSyncController).
 */
object SyncScheduler {
    private const val HISTORICAL_PERIODIC = "lifetrace_historical_sync"
    private const val HISTORICAL_NOW = "lifetrace_historical_sync_now"
    private const val LIVE_CATCH_UP = "lifetrace_live_catch_up"

    private val connected = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

    /** Safety net: runs roughly hourly whenever the network is available, even if the app is closed. */
    fun scheduleHistoricalSync(context: Context) {
        val request = PeriodicWorkRequestBuilder<HistoricalSyncWorker>(1, TimeUnit.HOURS)
            .setConstraints(connected)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(context)
            .enqueueUniquePeriodicWork(HISTORICAL_PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request)
    }

    /**
     * Start a sync as soon as a network is available (tracking started, app opened, boot,
     * connectivity regained). APPEND_OR_REPLACE so new data arriving mid-run is not lost.
     */
    fun enqueueHistoricalNow(context: Context) {
        val request = OneTimeWorkRequestBuilder<HistoricalSyncWorker>()
            .setConstraints(connected)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork(HISTORICAL_NOW, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }

    /** Deferred "last known location" push for when a live push failed while the phone was offline. */
    fun enqueueLiveCatchUp(context: Context) {
        val request = OneTimeWorkRequestBuilder<LiveSyncWorker>()
            .setConstraints(connected)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork(LIVE_CATCH_UP, ExistingWorkPolicy.REPLACE, request)
    }

    fun cancelAll(context: Context) {
        val wm = WorkManager.getInstance(context)
        wm.cancelUniqueWork(HISTORICAL_PERIODIC)
        wm.cancelUniqueWork(HISTORICAL_NOW)
        wm.cancelUniqueWork(LIVE_CATCH_UP)
    }
}
