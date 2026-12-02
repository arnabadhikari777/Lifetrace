package com.lifetrace.ai.domain.model

/** Pure (framework-free) GPS fix used by the detection / tracking engine. */
data class GpsPoint(
    val recordId: String,
    val latitude: Double,
    val longitude: Double,
    val timestampMs: Long,
    val accuracy: Float? = null,
    val speed: Float? = null,
    val bearing: Float? = null
)
