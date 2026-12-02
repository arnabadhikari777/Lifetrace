package com.lifetrace.ai.ui.screens.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.lifetrace.ai.data.local.export.DatabaseExportManager
import com.lifetrace.ai.data.remote.api.LifeTraceApiService
import com.lifetrace.ai.data.remote.dto.DevicePairRequest
import com.lifetrace.ai.security.DeviceCredentialStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val deviceId: String = "",
    val hasToken: Boolean = false,
    val pairing: Boolean = false,
    val message: String? = null,
    val exportPath: String? = null,
    val exportShareUri: android.net.Uri? = null
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    application: Application,
    private val credentialStore: DeviceCredentialStore,
    private val api: LifeTraceApiService,
    private val exportManager: DatabaseExportManager
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(
        SettingsUiState(
            deviceId = credentialStore.getOrCreateDeviceId(),
            hasToken = !credentialStore.getToken().isNullOrBlank()
        )
    )
    val uiState = _uiState.asStateFlow()

    fun pair(code: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(pairing = true, message = null) }
            try {
                val deviceId = credentialStore.getOrCreateDeviceId()
                val resp = api.pairDevice(
                    DevicePairRequest(
                        pairing_code = code,
                        device_id = deviceId,
                        device_name = "Android Device"
                    )
                )
                credentialStore.saveToken(resp.token)
                _uiState.update {
                    it.copy(pairing = false, hasToken = true, message = "Paired successfully")
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(pairing = false, message = "Pairing failed: ${e.message}")
                }
            }
        }
    }

    fun clearShare() = _uiState.update { it.copy(exportShareUri = null) }

    fun exportData() {
        viewModelScope.launch {
            try {
                val file = exportManager.exportToJson(getApplication())
                val uri = androidx.core.content.FileProvider.getUriForFile(
                    getApplication(), getApplication<Application>().packageName + ".fileprovider", file
                )
                _uiState.update { it.copy(exportPath = file.absolutePath, exportShareUri = uri) }
            } catch (e: Exception) {
                _uiState.update { it.copy(message = "Export failed: ${e.message}") }
            }
        }
    }
}
