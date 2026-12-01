package com.lifetrace.ai.location.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import android.util.Log
import com.lifetrace.ai.core.constants.AppConstants
import com.lifetrace.ai.location.service.LocationTrackingService
import com.lifetrace.ai.sync.SyncScheduler

/**
 * After reboot, re-schedule historical sync and, where permitted,
 * attempt to restore tracking.
 *
 * Android 12+ (API 31+) and especially 14+ restrict starting certain
 * foreground services from BOOT_COMPLETED. We therefore:
 * - Always re-enqueue the historical WorkManager job.
 * - Only start the location FGS when the platform still allows it
 *   (pre-S or when the app is in an eligible state).
 * - Never claim that tracking is guaranteed after every reboot.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_BOOT_COMPLETED) return

        val prefs: SharedPreferences =
            context.getSharedPreferences(AppConstants.PREFS_NAME, Context.MODE_PRIVATE)

        // Always restore periodic historical sync
        SyncScheduler.scheduleHistoricalSync(context)

        if (!prefs.getBoolean(AppConstants.KEY_TRACKING_ENABLED, false)) return

        // On API 31+ starting a location FGS from a background receiver is restricted.
        // We still attempt on older devices; on newer devices the user must open the app.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            try {
                LocationTrackingService.start(context)
            } catch (e: Exception) {
                Log.w(TAG, "Could not restart tracking after boot: ${e.message}")
            }
        } else {
            Log.i(TAG, "Tracking was enabled before reboot; open the app to resume location tracking.")
            // Optionally post a high-priority notification asking the user to open the app.
        }
    }

    companion object {
        private const val TAG = "BootReceiver"
    }
}
