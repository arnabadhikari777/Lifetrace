package com.lifetrace.ai.location.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationAvailability
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.lifetrace.ai.MainActivity
import com.lifetrace.ai.core.constants.AppConstants
import com.lifetrace.ai.data.repository.RecordResult
import com.lifetrace.ai.data.repository.TrackingRepository
import com.lifetrace.ai.location.battery.BatteryInfoProvider
import com.lifetrace.ai.location.permission.LocationPermissionManager
import com.lifetrace.ai.location.status.TrackingPrefs
import com.lifetrace.ai.location.status.TrackingStatus
import com.lifetrace.ai.location.status.TrackingStatusStore
import com.lifetrace.ai.sync.LiveSyncController
import com.lifetrace.ai.sync.SyncCoordinator
import com.lifetrace.ai.tracking.RawFix
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Foreground location service: collects fixes with the Fused Location Provider and stores every
 * one locally (Room) through [TrackingRepository]. It never waits for, or depends on, the network.
 *
 * Android limits honoured here:
 *  - foregroundServiceType="location" + FOREGROUND_SERVICE_LOCATION (manifest)
 *  - startForeground() is wrapped: on Android 12+ it can throw when we are restarted from the
 *    background; we then persist NEEDS_MANUAL_RESUME and show a "tap to resume" notification
 *    instead of crashing or silently claiming tracking is on.
 *  - system restarts (START_STICKY, null intent) only resume when the user had tracking enabled.
 */
@AndroidEntryPoint
class LocationTrackingService : Service() {

    @Inject lateinit var trackingRepository: TrackingRepository
    @Inject lateinit var batteryInfoProvider: BatteryInfoProvider
    @Inject lateinit var statusStore: TrackingStatusStore
    @Inject lateinit var prefs: SharedPreferences
    @Inject lateinit var liveSync: LiveSyncController
    @Inject lateinit var syncCoordinator: SyncCoordinator

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val fixes = Channel<Location>(Channel.UNLIMITED)   // single consumer => strict ordering
    private val fusedClient by lazy { LocationServices.getFusedLocationProviderClient(this) }
    private val permissions by lazy { LocationPermissionManager(this) }
    private var locationCallback: LocationCallback? = null
    private var providerReceiver: BroadcastReceiver? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var started = false
    private var stopRequested = false
    private var storedCount = 0L
    private var lastFixAt: Long? = null
    private var consecutiveDbErrors = 0

    override fun onCreate() {
        super.onCreate()
        createChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                handleUserStop()
                return START_NOT_STICKY
            }
            ACTION_START, ACTION_RESUME -> { /* explicit start from UI / boot: proceed */ }
            else -> {
                // null intent = system restart after process death. Only resume if the user wants tracking.
                if (!TrackingPrefs.isEnabled(prefs)) {
                    stopSelf()
                    return START_NOT_STICKY
                }
            }
        }

        // 1. Enter the foreground immediately (required within seconds of startForegroundService).
        if (!enterForeground(buildNotification("Starting…", ongoing = true))) {
            TrackingPrefs.writeStatus(prefs, TrackingStatus.NEEDS_MANUAL_RESUME, "Android did not allow the background restart")
            statusStore.reloadFromPrefs()
            postAttentionNotification("Tracking paused", "Android blocked an automatic restart. Tap to resume tracking.")
            stopSelf()
            return START_NOT_STICKY
        }
        isRunning = true
        statusStore.setServiceRunning(true)

        // 2. Permission check (can be revoked at any time).
        if (!permissions.hasFineLocation()) {
            onPermissionLost()
            return START_NOT_STICKY
        }

        if (!started) {
            started = true
            acquireWakeLock()
            registerProviderReceiver()
            serviceScope.launch {
                try { trackingRepository.prepare() } catch (e: Exception) { Log.e(TAG, "prepare failed", e) }
                startLocationUpdates()
                launch { consumeFixes() }
                launch { maintenanceLoop() }
                liveSync.start(this)
                syncCoordinator.onTrackingStarted()
            }
            applyProviderState()
        }
        return START_STICKY
    }

    // ---------------------------------------------------------------- location updates

    private fun startLocationUpdates() {
        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, AppConstants.LOCATION_INTERVAL_MS)
            .setMinUpdateIntervalMillis(AppConstants.LOCATION_FASTEST_INTERVAL_MS)
            .setMinUpdateDistanceMeters(AppConstants.LOCATION_MIN_DISTANCE_M)
            .setMaxUpdateDelayMillis(0)
            .setWaitForAccurateLocation(false)
            .build()

        val cb = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                result.locations.forEach { fixes.trySend(it) }
            }

            override fun onLocationAvailability(availability: LocationAvailability) {
                // Availability false = temporary signal loss or location switched off. No data is lost.
                if (!availability.isLocationAvailable) applyProviderState() else if (!stopRequested) markActive()
            }
        }
        locationCallback = cb
        try {
            fusedClient.requestLocationUpdates(request, cb, Looper.getMainLooper())
        } catch (se: SecurityException) {
            onPermissionLost()
        } catch (e: Exception) {
            Log.e(TAG, "requestLocationUpdates failed", e)
            statusStore.update(TrackingStatus.ERROR, "Could not start location updates")
        }
    }

    private suspend fun consumeFixes() {
        for (loc in fixes) {
            if (stopRequested) continue
            if (loc.time <= 0L || (loc.latitude == 0.0 && loc.longitude == 0.0)) continue
            try {
                val raw = RawFix(
                    latitude = loc.latitude,
                    longitude = loc.longitude,
                    timeMs = loc.time,
                    accuracy = if (loc.hasAccuracy()) loc.accuracy else null,
                    speed = if (loc.hasSpeed()) loc.speed else null,
                    altitude = if (loc.hasAltitude()) loc.altitude else null,
                    bearing = if (loc.hasBearing()) loc.bearing else null,
                    provider = loc.provider,
                    batteryPercent = batteryInfoProvider.getBatteryPercent()
                )
                if (trackingRepository.recordLocation(raw) is RecordResult.Stored) storedCount++
                consecutiveDbErrors = 0
                lastFixAt = loc.time
                statusStore.onFix(loc.time)
                if (!stopRequested) markActive()
                liveSync.onNewFix()            // signals only; never blocks recording
            } catch (e: Exception) {
                // Never crash the service because of one bad write; the fix stays visible in logs.
                Log.e(TAG, "Failed to record fix", e)
                consecutiveDbErrors++
                if (consecutiveDbErrors >= 3) statusStore.update(TrackingStatus.ERROR, "Local database error")
            }
        }
    }

    private suspend fun maintenanceLoop() {
        while (serviceScope.isActive) {
            delay(60_000)
            if (!permissions.hasFineLocation()) { onPermissionLost(); return }
            renewWakeLock()
            applyProviderState()
            refreshNotification()
        }
    }

    // ---------------------------------------------------------------- status / provider

    private fun markActive() {
        if (statusStore.state.value.status != TrackingStatus.ACTIVE) {
            statusStore.update(TrackingStatus.ACTIVE)
            refreshNotification()
        }
    }

    /** GPS/location switch handling: keep the service alive, tell the user, resume automatically. */
    private fun applyProviderState() {
        if (stopRequested) return
        if (!permissions.isLocationEnabled()) {
            if (statusStore.state.value.status != TrackingStatus.WAITING_FOR_GPS) {
                statusStore.update(TrackingStatus.WAITING_FOR_GPS, "Location is switched off on this phone")
                refreshNotification()
            }
        } else if (statusStore.state.value.status == TrackingStatus.WAITING_FOR_GPS) {
            markActive()
        } else if (statusStore.state.value.status == TrackingStatus.STOPPED ||
            statusStore.state.value.status == TrackingStatus.NEEDS_MANUAL_RESUME
        ) {
            markActive()
        }
    }

    private fun registerProviderReceiver() {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) = applyProviderState()
        }
        providerReceiver = receiver
        val filter = IntentFilter().apply {
            addAction(LocationManager.PROVIDERS_CHANGED_ACTION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) addAction(LocationManager.MODE_CHANGED_ACTION)
        }
        ContextCompat.registerReceiver(this, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    private fun onPermissionLost() {
        statusStore.update(TrackingStatus.PERMISSION_MISSING, "Location permission was removed")
        postAttentionNotification("Tracking stopped", "Location permission is missing. Tap to fix it.")
        teardown()
        stopForegroundCompat()
        stopSelf()
    }

    private fun handleUserStop() {
        stopRequested = true
        TrackingPrefs.setEnabled(prefs, false)          // the user's choice is persisted
        statusStore.update(TrackingStatus.STOPPED)
        // Entering the foreground first keeps this path valid if we were started with startForegroundService.
        if (!started) enterForeground(buildNotification("Stopping…", ongoing = false))
        teardown()
        serviceScope.launch {
            try { trackingRepository.closeOpenOnStop() } catch (e: Exception) { Log.e(TAG, "close on stop failed", e) }
            kotlinx.coroutines.withContext(Dispatchers.Main) {
                stopForegroundCompat()
                stopSelf()
            }
        }
    }

    private fun teardown() {
        locationCallback?.let { runCatching { fusedClient.removeLocationUpdates(it) } }
        locationCallback = null
        liveSync.stop()
        providerReceiver?.let { runCatching { unregisterReceiver(it) } }
        providerReceiver = null
        releaseWakeLock()
        started = false
    }

    // ---------------------------------------------------------------- wake lock

    private fun acquireWakeLock() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "lifetrace:tracking").apply {
            setReferenceCounted(false)
            acquire(WAKELOCK_TIMEOUT_MS)
        }
    }

    private fun renewWakeLock() {
        wakeLock?.acquire(WAKELOCK_TIMEOUT_MS)
    }

    private fun releaseWakeLock() {
        wakeLock?.let { if (it.isHeld) runCatching { it.release() } }
        wakeLock = null
    }

    // ---------------------------------------------------------------- notifications

    private fun enterForeground(notification: Notification): Boolean = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        true
    } catch (e: Exception) {   // ForegroundServiceStartNotAllowedException (API 31+), SecurityException (API 34+)
        Log.w(TAG, "startForeground refused: ${e.javaClass.simpleName}")
        false
    }

    private fun stopForegroundCompat() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) stopForeground(STOP_FOREGROUND_REMOVE)
        else @Suppress("DEPRECATION") stopForeground(true)
    }

    @SuppressLint("MissingPermission")
    private fun refreshNotification() {
        if (stopRequested || !started) return
        val state = statusStore.state.value
        val text = when (state.status) {
            TrackingStatus.WAITING_FOR_GPS -> "Location is off - waiting for GPS (history so far is safe)"
            TrackingStatus.ERROR -> state.detail ?: "Local error"
            else -> {
                val last = lastFixAt?.let { "last fix ${(System.currentTimeMillis() - it) / 1000}s ago" } ?: "waiting for first fix"
                "Recording on this phone · $last"
            }
        }
        runCatching {
            NotificationManagerCompat.from(this).apply {
                if (permissions.hasNotificationPermission()) notify(NOTIFICATION_ID, buildNotification(text, true))
            }
        }
    }

    private fun buildNotification(text: String, ongoing: Boolean): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this, 1, Intent(this, LocationTrackingService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("LifeTrace AI is tracking")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentIntent(openIntent)
            .addAction(0, "Stop", stopIntent)
            .setOngoing(ongoing)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun postAttentionNotification(title: String, text: String) =
        postAttention(this, title, text)

    private fun createChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Location tracking", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Shown while LifeTrace AI records your location"
                }
            )
            nm.createNotificationChannel(
                NotificationChannel(ATTENTION_CHANNEL_ID, "Tracking needs attention", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Shown when tracking stopped and needs you to open the app"
                }
            )
        }
    }

    // ---------------------------------------------------------------- lifecycle

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        // NOTE: the user's "tracking enabled" preference is deliberately NOT changed here:
        // a system kill is not a user stop. START_STICKY / the app / the boot receiver resume it.
        teardown()
        isRunning = false
        statusStore.setServiceRunning(false)
        fixes.close()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "LocationTrackingSvc"
        const val CHANNEL_ID = "lifetrace_location"
        const val ATTENTION_CHANNEL_ID = "lifetrace_attention"
        const val NOTIFICATION_ID = 1001
        const val ATTENTION_NOTIFICATION_ID = 1002
        const val ACTION_START = "com.lifetrace.ai.START_TRACKING"
        const val ACTION_RESUME = "com.lifetrace.ai.RESUME_TRACKING"
        const val ACTION_STOP = "com.lifetrace.ai.STOP_TRACKING"
        private const val WAKELOCK_TIMEOUT_MS = 15 * 60_000L

        /** Process-wide flag (UI uses it to detect "enabled but not running"). */
        @Volatile var isRunning = false
            private set

        /**
         * Starts the service. Returns false (and does nothing) if location permission is missing:
         * calling startForegroundService() without being able to enter the foreground would crash.
         */
        fun start(context: Context, resume: Boolean = false): Boolean {
            if (!LocationPermissionManager(context).hasFineLocation()) return false
            val intent = Intent(context, LocationTrackingService::class.java)
                .setAction(if (resume) ACTION_RESUME else ACTION_START)
            return try {
                ContextCompat.startForegroundService(context, intent)
                true
            } catch (e: Exception) {   // background-start restrictions
                Log.w(TAG, "Could not start service: ${e.javaClass.simpleName}")
                false
            }
        }

        fun stop(context: Context) {
            val prefs = context.getSharedPreferences(AppConstants.PREFS_NAME, Context.MODE_PRIVATE)
            TrackingPrefs.setEnabled(prefs, false)
            try {
                context.startService(Intent(context, LocationTrackingService::class.java).setAction(ACTION_STOP))
            } catch (e: Exception) {
                context.stopService(Intent(context, LocationTrackingService::class.java))
            }
        }

        /** High-priority "open the app" notification, usable from the service and the boot receiver. */
        @SuppressLint("MissingPermission")
        fun postAttention(context: Context, title: String, text: String) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.getSystemService(NotificationManager::class.java).createNotificationChannel(
                    NotificationChannel(ATTENTION_CHANNEL_ID, "Tracking needs attention", NotificationManager.IMPORTANCE_HIGH)
                )
            }
            if (!LocationPermissionManager(context).hasNotificationPermission()) return
            val open = PendingIntent.getActivity(
                context, 2, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val n = NotificationCompat.Builder(context, ATTENTION_CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(open)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .build()
            runCatching { NotificationManagerCompat.from(context).notify(ATTENTION_NOTIFICATION_ID, n) }
        }
    }
}
