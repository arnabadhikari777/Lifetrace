package com.lifetrace.ai.domain.model

data class VisitedPlace(
    val placeId: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val visitCount: Int,
    val totalDurationSeconds: Long
)
