package com.lifetrace.ai.tracking

import java.util.Locale
import java.util.UUID

/** Framework-free copy of the fields we keep from an android.location.Location. */
data class RawFix(
    val latitude: Double,
    val longitude: Double,
    val timeMs: Long,
    val accuracy: Float? = null,
    val speed: Float? = null,
    val altitude: Double? = null,
    val bearing: Float? = null,
    val provider: String? = null,
    val batteryPercent: Int? = null
)

object RecordIds {
    /**
     * Deterministic record ID: the same physical fix always maps to the same ID, so a duplicate
     * callback (or a retry) can never create a second row, and server uploads are idempotent.
     */
    fun forFix(deviceId: String, f: RawFix): String =
        UUID.nameUUIDFromBytes(
            String.format(Locale.US, "%s|%d|%s|%.6f|%.6f", deviceId, f.timeMs, f.provider ?: "", f.latitude, f.longitude)
                .toByteArray()
        ).toString()
}
