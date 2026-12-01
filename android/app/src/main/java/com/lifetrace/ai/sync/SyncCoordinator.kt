package com.lifetrace.ai.sync

import android.content.Context
import com.lifetrace.ai.data.repository.SyncRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SyncCoordinator @Inject constructor(
    @ApplicationContext private val context: Context,
    private val syncRepository: SyncRepository,
    private val connectivityMonitor: ConnectivityMonitor
) {
    fun startPeriodicHistoricalSync() {
        SyncScheduler.scheduleHistoricalSync(context)
    }

    suspend fun pushLiveIfOnline() {
        if (connectivityMonitor.isOnline()) {
            try {
                syncRepository.pushLiveLocation()
            } catch (_: Exception) { /* retry later */ }
        }
    }

    suspend fun flushPendingGps() {
        if (connectivityMonitor.isOnline()) {
            try {
                syncRepository.uploadPendingGps()
            } catch (_: Exception) { }
        }
    }
}
