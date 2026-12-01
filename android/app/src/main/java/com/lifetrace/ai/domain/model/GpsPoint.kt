package com.lifetrace.ai.domain.model

data class GpsPoint(
    val recordId: String,
    val latitude: Double,
    val longitude: Double,
    val timestampMs: Long,
    val accuracy: Float? = null,
    val speed: Float? = null
)
