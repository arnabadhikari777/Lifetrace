package com.lifetrace.ai.ui.screens.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lifetrace.ai.core.constants.AppConstants
import com.lifetrace.ai.data.local.dao.GpsRecordDao
import com.lifetrace.ai.data.local.dao.PlaceVisitDao
import com.lifetrace.ai.data.local.dao.SyncStateDao
import com.lifetrace.ai.data.local.dao.VisitedPlaceDao
import com.lifetrace.ai.data.repository.SyncKeys
import com.lifetrace.ai.data.repository.SyncRepository
import com.lifetrace.ai.location.permission.LocationPermissionManager
import com.lifetrace.ai.location.service.LocationTrackingService
import com.lifetrace.ai.location.status.TrackingStatus
import com.lifetrace.ai.location.status.TrackingStatusStore
import com.lifetrace.ai.security.DeviceCredentialStore
import com.lifetrace.ai.sync.ConnectivityMonitor
import com.lifetrace.ai.sync.SyncCoordinator
import com.lifetrace.ai.sync.SyncScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Local tracking and cloud sync are reported separately on purpose. */
data class HomeUiState(
    // ---- local tracking ----
    val trackingEnabled: Boolean = false,
    val trackingStatus: TrackingStatus = TrackingStatus.STOPPED,
    val trackingDetail: String? = null,
    val serviceRunning: Boolean = false,
    val lastFixAtMs: Long? = null,
    val hasFineLocation: Boolean = false,
    val hasBackgroundLocation: Boolean = false,
    val hasNotificationPermission: Boolean = true,
    val gpsEnabled: Boolean = true,
    val batteryUnrestricted: Boolean = false,
    // ---- stored on phone ----
    val recordCount: Long = 0,
    val placeCount: Long = 0,
    val visitCount: Long = 0,
    // ---- cloud sync ----
    val paired: Boolean = false,
    val online: Boolean = true,
    val pendingSync: Long = 0,
    val parkedRecords: Long = 0,
    val lastSyncSuccessAt: Long? = null,
    val lastSyncError: String? = null,
    val syncing: Boolean = false,
    val message: String? = null
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    application: Application,
    private val gpsRecordDao: GpsRecordDao,
    private val visitedPlaceDao: VisitedPlaceDao,
    private val placeVisitDao: PlaceVisitDao,
    private val syncStateDao: SyncStateDao,
    private val credentialStore: DeviceCredentialStore,
    private val statusStore: TrackingStatusStore,
    private val syncRepository: SyncRepository,
    private val syncCoordinator: SyncCoordinator,
    private val connectivity: ConnectivityMonitor
) : AndroidViewModel(application) {

    private val perms = LocationPermissionManager(application)
    private val _uiState = MutableStateFlow(HomeUiState(trackingEnabled = credentialStore.isTrackingEnabled()))
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        statusStore.reloadFromPrefs()
        viewModelScope.launch { statusStore.state.collect { s ->
            _uiState.update {
                it.copy(
                    trackingStatus = s.status, trackingDetail = s.detail,
                    serviceRunning = LocationTrackingService.isRunning, lastFixAtMs = s.lastFixAtMs
                )
            }
        } }
        viewModelScope.launch { gpsRecordDao.observeCount().collect { c -> _uiState.update { it.copy(recordCount = c) } } }
        viewModelScope.launch { gpsRecordDao.observeUnsyncedCount().collect { c ->
            _uiState.update { it.copy(pendingSync = c) }
            refreshParked()
        } }
        viewModelScope.launch { syncStateDao.observeAll().collect { rows ->
            val m = rows.associate { it.key to it.value }
            _uiState.update {
                it.copy(
                    lastSyncSuccessAt = m[SyncKeys.LAST_SUCCESS_AT]?.toLongOrNull(),
                    lastSyncError = m[SyncKeys.LAST_ERROR]?.ifBlank { null }
                )
            }
        } }
        viewModelScope.launch { connectivity.onlineFlow().collect { o -> _uiState.update { it.copy(online = o) } } }
        refreshEnvironment()
        resumeIfNeeded()
        syncCoordinator.startPeriodicHistoricalSync()
        SyncScheduler.enqueueHistoricalNow(application)
    }

    /** Re-read permissions / GPS switch / battery setting (call on every ON_RESUME). */
    fun refreshEnvironment() {
        viewModelScope.launch {
            statusStore.reloadFromPrefs()
            _uiState.update {
                it.copy(
                    trackingEnabled = credentialStore.isTrackingEnabled(),
                    serviceRunning = LocationTrackingService.isRunning,
                    hasFineLocation = perms.hasFineLocation(),
                    hasBackgroundLocation = perms.hasBackgroundLocation(),
                    hasNotificationPermission = perms.hasNotificationPermission(),
                    gpsEnabled = perms.isLocationEnabled(),
                    batteryUnrestricted = perms.isIgnoringBatteryOptimizations(),
                    paired = !credentialStore.getToken().isNullOrBlank(),
                    placeCount = visitedPlaceDao.count(),
                    visitCount = placeVisitDao.count()
                )
            }
            refreshParked()
        }
    }

    private suspend fun refreshParked() {
        val parked = gpsRecordDao.countParked(AppConstants.SYNC_MAX_FAIL_COUNT)
        _uiState.update { it.copy(parkedRecords = parked) }
    }

    /** App reopened: if the user wants tracking and the service is not running, restart it. */
    private fun resumeIfNeeded() {
        if (credentialStore.isTrackingEnabled() && !LocationTrackingService.isRunning && perms.hasFineLocation()) {
            val ok = LocationTrackingService.start(getApplication(), resume = true)
            if (!ok) statusStore.update(TrackingStatus.NEEDS_MANUAL_RESUME, "Android did not allow the restart - tap Resume")
        }
    }

    /** Called by the UI once location permission is available. */
    fun startTracking() {
        val app = getApplication<Application>()
        if (!perms.hasFineLocation()) {
            _uiState.update { it.copy(message = "Location permission is needed to track.") }
            return
        }
        credentialStore.setTrackingEnabled(true)
        val ok = LocationTrackingService.start(app)
        if (!ok) {
            statusStore.update(TrackingStatus.NEEDS_MANUAL_RESUME, "Could not start the tracking service")
        }
        syncCoordinator.onTrackingStarted()
        _uiState.update { it.copy(trackingEnabled = true, message = if (ok) null else "Could not start tracking. Try again.") }
        refreshEnvironment()
    }

    fun stopTracking() {
        credentialStore.setTrackingEnabled(false)
        LocationTrackingService.stop(getApplication())
        statusStore.update(TrackingStatus.STOPPED)
        _uiState.update { it.copy(trackingEnabled = false) }
    }

    fun syncNow() {
        viewModelScope.launch {
            _uiState.update { it.copy(syncing = true, message = null) }
            val report = syncRepository.syncAllPending(trackingStatus = statusStore.state.value.status.name)
            val msg = when {
                report.notPaired -> "Not paired yet. Open Settings and enter a pairing code. Your data stays on the phone."
                report.error != null -> "Sync failed: ${report.error}. Records stay on the phone and will be retried."
                report.uploaded == 0 -> "Everything is already synced."
                else -> "Uploaded ${report.uploaded} items."
            }
            _uiState.update { it.copy(syncing = false, message = msg) }
            refreshEnvironment()
        }
    }

    fun retryParked() {
        viewModelScope.launch {
            syncRepository.resetParkedRecords()
            syncNow()
        }
    }

    fun dismissMessage() = _uiState.update { it.copy(message = null) }
}
