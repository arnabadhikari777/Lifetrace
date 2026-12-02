package com.lifetrace.ai.location.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.lifetrace.ai.core.constants.AppConstants
import com.lifetrace.ai.location.permission.LocationPermissionManager
import com.lifetrace.ai.location.service.LocationTrackingService
import com.lifetrace.ai.location.status.TrackingPrefs
import com.lifetrace.ai.location.status.TrackingStatus
import com.lifetrace.ai.sync.SyncScheduler

/**
 * Best legitimate recovery after reboot / app update. Never bypasses Android restrictions and
 * never promises that tracking resumed:
 *
 *  - History upload (WorkManager) is always re-scheduled.
 *  - If the user had tracking enabled, we TRY to restart the foreground service. BOOT_COMPLETED and
 *    MY_PACKAGE_REPLACED are exempt from Android 12's background-start ban, but location access
 *    from the background still needs "Allow all the time", and OEM battery managers or Android 15+
 *    can still refuse.
 *  - If we cannot (missing permission, exception), we persist NEEDS_MANUAL_RESUME (shown on the
 *    home screen) and post a "tap to resume" notification.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return

        val prefs = context.getSharedPreferences(AppConstants.PREFS_NAME, Context.MODE_PRIVATE)
        SyncScheduler.scheduleHistoricalSync(context)
        SyncScheduler.enqueueHistoricalNow(context)

        if (!TrackingPrefs.isEnabled(prefs)) return

        val perms = LocationPermissionManager(context)
        if (!perms.hasFineLocation() || !perms.hasBackgroundLocation()) {
            TrackingPrefs.writeStatus(
                prefs, TrackingStatus.NEEDS_MANUAL_RESUME,
                "Phone restarted. Background location permission is missing - open the app to resume."
            )
            LocationTrackingService.postAttention(
                context, "Tracking is paused",
                "The phone restarted and Android needs your permission to track in the background. Tap to resume."
            )
            return
        }

        val started = try {
            LocationTrackingService.start(context, resume = true)
        } catch (e: Exception) {
            Log.w(TAG, "Could not restart tracking: ${e.javaClass.simpleName}")
            false
        }
        if (!started) {
            TrackingPrefs.writeStatus(
                prefs, TrackingStatus.NEEDS_MANUAL_RESUME,
                "Phone restarted and Android did not allow tracking to restart automatically."
            )
            LocationTrackingService.postAttention(
                context, "Tracking is paused",
                "Android did not allow tracking to restart after the phone restarted. Tap to resume."
            )
        }
        // If it did start, the service itself reports ACTIVE once the first fix arrives.
    }

    private companion object {
        const val TAG = "BootReceiver"
    }
}
