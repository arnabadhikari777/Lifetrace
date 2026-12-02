package com.lifetrace.ai

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class LifeTraceApplication : Application(), Configuration.Provider {

    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject lateinit var syncCoordinator: com.lifetrace.ai.sync.SyncCoordinator

    override fun onCreate() {
        super.onCreate()
        // Safety-net history upload: runs whenever a network is available, even with the UI closed.
        syncCoordinator.startPeriodicHistoricalSync()
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()
}
