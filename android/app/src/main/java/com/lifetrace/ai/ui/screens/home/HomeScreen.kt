package com.lifetrace.ai.ui.screens.home

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.lifetrace.ai.location.status.TrackingStatus
import java.text.DateFormat
import java.util.Date

@Composable
fun HomeScreen(viewModel: HomeViewModel = hiltViewModel()) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) viewModel.refreshEnvironment() }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    val locationLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        viewModel.refreshEnvironment()
        if (result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        ) viewModel.startTracking()
    }
    val backgroundLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        viewModel.refreshEnvironment()
    }

    fun openAppSettings() {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    fun onStartClicked() {
        if (state.hasFineLocation) {
            viewModel.startTracking()
        } else {
            val perms = mutableListOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) perms += Manifest.permission.POST_NOTIFICATIONS
            locationLauncher.launch(perms.toTypedArray())
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("LifeTrace AI", style = MaterialTheme.typography.headlineSmall)

        // ------------------------------------------------ LOCAL TRACKING
        Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Tracking on this phone", style = MaterialTheme.typography.titleMedium)
                Text(trackingHeadline(state), style = MaterialTheme.typography.bodyLarge)
                state.lastFixAtMs?.let { Text("Last location recorded: ${formatTime(it)}", style = MaterialTheme.typography.bodySmall) }
                Text("Stored on this phone: ${state.recordCount} points · ${state.visitCount} visits · ${state.placeCount} places",
                    style = MaterialTheme.typography.bodySmall)

                val running = state.trackingEnabled && state.serviceRunning &&
                    state.trackingStatus != TrackingStatus.PERMISSION_MISSING
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (running || (state.trackingEnabled && state.trackingStatus == TrackingStatus.ACTIVE)) {
                        Button(onClick = viewModel::stopTracking) { Text("Stop tracking") }
                    } else {
                        Button(onClick = ::onStartClicked) {
                            Text(if (state.trackingEnabled) "Resume tracking" else "Start tracking")
                        }
                    }
                }
            }
        }

        // ------------------------------------------------ PERMISSION / DEVICE GUIDANCE
        if (!state.hasFineLocation) {
            Guidance("Location permission is missing",
                "Tracking cannot record without it. Tap Start tracking and choose \"Precise\" location.") {
                OutlinedButton(onClick = ::openAppSettings) { Text("Open app settings") }
            }
        } else if (!state.hasBackgroundLocation) {
            Guidance("Background location is not allowed",
                "Without \"Allow all the time\", Android may stop recording when the app is closed and cannot restart tracking after a reboot. " +
                    "Open app settings → Permissions → Location → Allow all the time.") {
                OutlinedButton(onClick = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) openAppSettings()
                    else backgroundLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                }) { Text("Allow all the time") }
            }
        }
        if (state.hasFineLocation && !state.gpsEnabled) {
            Guidance("Location is switched off",
                "Turn on Location in the phone's quick settings. Tracking resumes by itself; nothing recorded so far is lost.") {
                OutlinedButton(onClick = {
                    context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }) { Text("Location settings") }
            }
        }
        if (!state.hasNotificationPermission) {
            Guidance("Notifications are blocked",
                "Android still runs the tracking service, but you will not see the \"tracking\" notification or restart prompts.") {
                OutlinedButton(onClick = ::openAppSettings) { Text("Open app settings") }
            }
        }
        if (!state.batteryUnrestricted) {
            Guidance("Battery optimisation is on",
                "Some phones stop background apps aggressively. Choose \"Unrestricted\"/\"Don't optimise\" for LifeTrace AI for the most reliable tracking.") {
                OutlinedButton(onClick = {
                    context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }) { Text("Battery settings") }
            }
        }

        // ------------------------------------------------ CLOUD SYNC (independent)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Cloud backup (sync)", style = MaterialTheme.typography.titleMedium)
                Text(
                    when {
                        !state.paired -> "Not paired - nothing is uploaded. Your data is safe on this phone."
                        !state.online -> "No internet. This is fine: tracking continues and records wait on the phone."
                        state.pendingSync > 0 -> "Online. ${state.pendingSync} points waiting to upload."
                        else -> "Online. Everything recorded so far is backed up."
                    }
                )
                Text("Last successful sync: ${state.lastSyncSuccessAt?.let(::formatTime) ?: "never"}",
                    style = MaterialTheme.typography.bodySmall)
                state.lastSyncError?.let {
                    Text("Last sync problem: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
                if (state.parkedRecords > 0) {
                    Text("${state.parkedRecords} points were repeatedly rejected by the server. They are kept on the phone.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = viewModel::syncNow, enabled = !state.syncing) {
                        Text(if (state.syncing) "Syncing…" else "Sync now")
                    }
                    if (state.parkedRecords > 0) OutlinedButton(onClick = viewModel::retryParked) { Text("Retry rejected") }
                }
            }
        }

        state.message?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium)
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Guidance(title: String, body: String, action: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(body, style = MaterialTheme.typography.bodySmall)
            action()
        }
    }
}

private fun trackingHeadline(s: HomeUiState): String = when {
    s.trackingStatus == TrackingStatus.PERMISSION_MISSING -> "Tracking stopped: location permission is missing."
    s.trackingStatus == TrackingStatus.NEEDS_MANUAL_RESUME ->
        (s.trackingDetail ?: "Tracking was interrupted.") + " Tap Resume tracking. Tracking after a reboot is not guaranteed on every phone."
    s.trackingStatus == TrackingStatus.ERROR -> "Local problem: ${s.trackingDetail ?: "unknown"}."
    s.trackingEnabled && s.trackingStatus == TrackingStatus.WAITING_FOR_GPS -> "Tracking is on, but location is switched off - waiting for GPS."
    s.trackingEnabled && !s.serviceRunning -> "Tracking is switched on but the service is not running. Tap Resume tracking."
    s.trackingEnabled && s.trackingStatus == TrackingStatus.ACTIVE -> "Tracking is ACTIVE - recording to this phone."
    s.trackingEnabled -> "Tracking is starting - waiting for the first GPS fix…"
    else -> "Tracking is stopped."
}

private fun formatTime(ms: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(ms))
