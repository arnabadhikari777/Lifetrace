package com.lifetrace.ai.ui.screens.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lifetrace.ai.data.local.dao.GpsRecordDao
import com.lifetrace.ai.data.local.dao.VisitedPlaceDao
import com.lifetrace.ai.location.service.LocationTrackingService
import com.lifetrace.ai.security.DeviceCredentialStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class HomeUiState(
    val trackingEnabled: Boolean = false,
    val recordCount: Long = 0,
    val pendingSync: Long = 0,
    val placeCount: Long = 0,
    val message: String? = null
)

@HiltViewModel
class HomeViewModel @Inject constructor(
    application: Application,
    private val gpsRecordDao: GpsRecordDao,
    private val visitedPlaceDao: VisitedPlaceDao,
    private val credentialStore: DeviceCredentialStore
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(HomeUiState(trackingEnabled = credentialStore.isTrackingEnabled()))
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    recordCount = gpsRecordDao.count(),
                    pendingSync = gpsRecordDao.countUnsynced(),
                    placeCount = visitedPlaceDao.count(),
                    trackingEnabled = credentialStore.isTrackingEnabled()
                )
            }
        }
    }

    fun toggleTracking() {
        val app = getApplication<Application>()
        val enable = !credentialStore.isTrackingEnabled()
        credentialStore.setTrackingEnabled(enable)
        if (enable) {
            LocationTrackingService.start(app)
        } else {
            LocationTrackingService.stop(app)
        }
        _uiState.update { it.copy(trackingEnabled = enable) }
    }
}
