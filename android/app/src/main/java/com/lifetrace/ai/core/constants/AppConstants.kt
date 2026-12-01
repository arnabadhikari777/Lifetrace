package com.lifetrace.ai.core.constants

object AppConstants {
    const val LOCATION_INTERVAL_MS = 15_000L          // 15 seconds
    const val LOCATION_FASTEST_INTERVAL_MS = 8_000L
    const val LOCATION_MIN_DISTANCE_M = 8f
    const val LIVE_SYNC_INTERVAL_MS = 90_000L         // ~1.5 min
    const val HISTORICAL_SYNC_INTERVAL_HOURS = 1L
    const val STATIONARY_RADIUS_M = 40.0
    const val STATIONARY_DURATION_MS = 5 * 60_000L    // 5 minutes
    const val WALKING_SPEED_MAX_MPS = 2.5f
    const val VEHICLE_SPEED_MIN_MPS = 4.0f
    const val PREFS_NAME = "lifetrace_prefs"
    const val KEY_TRACKING_ENABLED = "tracking_enabled"
    const val KEY_DEVICE_ID = "device_id"
    const val KEY_ONBOARDING_DONE = "onboarding_done"
}
