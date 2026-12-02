package com.lifetrace.ai.location.status

import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject
import javax.inject.Singleton

data class TrackingState(
    val status: TrackingStatus = TrackingStatus.STOPPED,
    val detail: String? = null,
    val lastFixAtMs: Long? = null,
    val serviceRunning: Boolean = false
)

/** Observable view of the tracking status; persisted copy lives in SharedPreferences. */
@Singleton
class TrackingStatusStore @Inject constructor(private val prefs: SharedPreferences) {
    private val _state = MutableStateFlow(
        TrackingPrefs.readStatus(prefs).let { TrackingState(status = it.first, detail = it.second) }
    )
    val state: StateFlow<TrackingState> = _state.asStateFlow()

    fun update(status: TrackingStatus, detail: String? = null) {
        TrackingPrefs.writeStatus(prefs, status, detail)
        _state.update { it.copy(status = status, detail = detail) }
    }

    fun onFix(timeMs: Long) {
        _state.update { it.copy(lastFixAtMs = timeMs) }
    }

    fun setServiceRunning(running: Boolean) {
        _state.update { it.copy(serviceRunning = running) }
    }

    /** Re-read what the BootReceiver (or a previous process) persisted. */
    fun reloadFromPrefs() {
        val (s, d) = TrackingPrefs.readStatus(prefs)
        _state.update { it.copy(status = s, detail = d) }
    }
}
