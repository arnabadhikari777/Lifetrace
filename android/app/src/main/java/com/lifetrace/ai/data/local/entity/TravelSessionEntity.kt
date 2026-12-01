package com.lifetrace.ai.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "travel_sessions",
    indices = [
        Index(value = ["sessionId"], unique = true),
        Index(value = ["startTime"])
    ]
)
data class TravelSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionId: String,
    val startLatitude: Double? = null,
    val startLongitude: Double? = null,
    val endLatitude: Double? = null,
    val endLongitude: Double? = null,
    val startTime: Long,
    val endTime: Long? = null,
    val durationSeconds: Long? = null,
    val distanceMeters: Double? = null,
    val movementType: String? = null,
    val pointCount: Int = 0,
    val isComplete: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long
)
