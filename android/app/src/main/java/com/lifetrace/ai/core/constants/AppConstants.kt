package com.lifetrace.ai.core.constants

object AppConstants {
    // --- Location request (reliability over battery; personal app) ---
    const val LOCATION_INTERVAL_MS = 10_000L
    const val LOCATION_FASTEST_INTERVAL_MS = 5_000L
    // 0 on purpose: a distance filter would stop fixes while stationary, which makes
    // visit durations impossible to measure reliably.
    const val LOCATION_MIN_DISTANCE_M = 0f

    // --- Sync ---
    const val LIVE_SYNC_INTERVAL_MS = 90_000L         // foreground-service driven, not WorkManager
    const val HISTORICAL_SYNC_INTERVAL_HOURS = 1L
    const val SYNC_BATCH_SIZE = 200
    const val SYNC_MAX_BATCHES_PER_RUN = 25
    const val SYNC_MAX_FAIL_COUNT = 5                 // records rejected this often are parked (kept locally)

    // --- Fix quality ---
    const val MAX_ACCEPTABLE_ACCURACY_M = 100f
    const val MAX_PLAUSIBLE_SPEED_MPS = 70.0          // ~252 km/h; faster implied jumps are suspect
    const val JUMP_CONFIRM_RADIUS_M = 150.0
    const val SIGNAL_GAP_MS = 3 * 60_000L             // speeds are not computed across larger gaps

    // --- Movement classification ---
    const val STATIONARY_SPEED_MPS = 0.5f
    const val WALKING_SPEED_MAX_MPS = 2.5f
    const val VEHICLE_SPEED_MIN_MPS = 4.0f
    const val HYSTERESIS_COUNT = 3
    const val VEHICLE_EXIT_HOLD_MS = 90_000L

    // --- Visits ---
    const val STATIONARY_RADIUS_M = 40.0
    const val STATIONARY_DURATION_MS = 5 * 60_000L    // dwell needed to confirm a visit
    const val DEPARTURE_CONFIRM_MS = 90_000L
    const val DEPARTURE_FAR_FACTOR = 3.0
    const val PLACE_MERGE_RADIUS_M = 80.0
    const val STATIONARY_MIN_STORE_INTERVAL_MS = 60_000L
    const val STATIONARY_STORE_MOVE_M = 10.0

    // --- Travel sessions ---
    const val TRAVEL_MIN_DISTANCE_M = 80.0
    const val TRAVEL_MAX_GAP_MS = 5 * 60_000L
    const val TRAVEL_STOP_END_MS = 3 * 60_000L

    // --- Preferences ---
    const val PREFS_NAME = "lifetrace_prefs"
    const val KEY_TRACKING_ENABLED = "tracking_enabled"
    const val KEY_TRACKING_STATUS = "tracking_status"
    const val KEY_TRACKING_STATUS_AT = "tracking_status_at"
    const val KEY_DEVICE_ID = "device_id"
    const val KEY_ONBOARDING_DONE = "onboarding_done"
}
