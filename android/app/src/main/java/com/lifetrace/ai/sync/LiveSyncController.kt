package com.lifetrace.ai.sync

import com.lifetrace.ai.core.constants.AppConstants
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Live ("last known location") uploads while the tracking foreground service is running.
 * Lives in the service's scope, so it is precise, compatible with background limits, and
 * completely decoupled from location recording.
 */
@Singleton
class LiveSyncController @Inject constructor(
    private val coordinator: SyncCoordinator,
    private val connectivity: ConnectivityMonitor
) {
    private val trigger = Channel<Unit>(Channel.CONFLATED)
    private var job: Job? = null
    @Volatile private var lastAttemptAtMs = 0L

    fun start(scope: CoroutineScope) {
        job?.cancel()
        job = scope.launch {
            launch {
                connectivity.onlineFlow().distinctUntilChanged().collect { online ->
                    if (online) coordinator.onConnectivityRestored()
                }
            }
            while (isActive) {
                lastAttemptAtMs = System.currentTimeMillis()
                coordinator.pushLiveIfOnline()
                // wait for the interval, or earlier if a fresh fix asks for a push
                withTimeoutOrNull(AppConstants.LIVE_SYNC_INTERVAL_MS) { trigger.receive() }
                // never faster than the interval
                val wait = AppConstants.LIVE_SYNC_INTERVAL_MS - (System.currentTimeMillis() - lastAttemptAtMs)
                if (wait > 0) kotlinx.coroutines.delay(wait)
            }
        }
    }

    /** Called by the service after every stored fix. Cheap; only signals. */
    fun onNewFix() {
        if (System.currentTimeMillis() - lastAttemptAtMs >= AppConstants.LIVE_SYNC_INTERVAL_MS) {
            trigger.trySend(Unit)
        }
    }

    fun stop() {
        job?.cancel()
        job = null
    }
}
