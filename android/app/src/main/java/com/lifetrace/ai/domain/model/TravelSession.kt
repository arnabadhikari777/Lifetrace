package com.lifetrace.ai.domain.model

data class TravelSession(
    val sessionId: String,
    val startTimeMs: Long,
    val endTimeMs: Long?,
    val distanceMeters: Double?,
    val movementType: String?
)
