package com.lifetrace.ai.location.status

import android.content.SharedPreferences
import com.lifetrace.ai.core.constants.AppConstants

/**
 * Local tracking state, independent from cloud sync. "No internet" is never a tracking failure.
 */
enum class TrackingStatus {
    /** User has not enabled tracking. */
    STOPPED,
    /** Service running, location updates requested, fixes arriving. */
    ACTIVE,
    /** Service running but the device location switch / GPS is off. */
    WAITING_FOR_GPS,
    /** Location permission is missing or was revoked. */
    PERMISSION_MISSING,
    /** Tracking was enabled but Android did not let us restart it; user must open the app. */
    NEEDS_MANUAL_RESUME,
    /** Unexpected local error (e.g. database). */
    ERROR
}

/** Plain SharedPreferences helpers so non-Hilt components (BootReceiver) can use them too. */
object TrackingPrefs {
    fun isEnabled(prefs: SharedPreferences) = prefs.getBoolean(AppConstants.KEY_TRACKING_ENABLED, false)

    fun setEnabled(prefs: SharedPreferences, enabled: Boolean) {
        prefs.edit().putBoolean(AppConstants.KEY_TRACKING_ENABLED, enabled).apply()
    }

    fun writeStatus(prefs: SharedPreferences, status: TrackingStatus, detail: String? = null, now: Long = System.currentTimeMillis()) {
        prefs.edit()
            .putString(AppConstants.KEY_TRACKING_STATUS, status.name + "|" + (detail ?: ""))
            .putLong(AppConstants.KEY_TRACKING_STATUS_AT, now)
            .apply()
    }

    fun readStatus(prefs: SharedPreferences): Pair<TrackingStatus, String?> {
        val raw = prefs.getString(AppConstants.KEY_TRACKING_STATUS, null) ?: return TrackingStatus.STOPPED to null
        val name = raw.substringBefore('|')
        val detail = raw.substringAfter('|', "").ifEmpty { null }
        val status = runCatching { TrackingStatus.valueOf(name) }.getOrDefault(TrackingStatus.STOPPED)
        return status to detail
    }
}
