package com.lifetrace.ai.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** One stay at a place: arrival, departure, duration. Added in DB v2. */
@Entity(
    tableName = "place_visits",
    indices = [
        Index(value = ["visitId"], unique = true),
        Index(value = ["arrivalTime"]),
        Index(value = ["placeId"]),
        Index(value = ["synced"]),
        Index(value = ["isComplete"])
    ]
)
data class PlaceVisitEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val visitId: String,
    val placeId: String,
    val latitude: Double,
    val longitude: Double,
    val arrivalTime: Long,
    /** Latest fix time seen inside the place (used to recover an unfinished visit). */
    val lastSeenTime: Long,
    /** Null while the visit is still open. */
    val departureTime: Long? = null,
    @ColumnInfo(defaultValue = "0") val durationSeconds: Long = 0,
    val meanAccuracy: Float? = null,
    @ColumnInfo(defaultValue = "0") val pointCount: Int = 0,
    @ColumnInfo(defaultValue = "0") val isComplete: Boolean = false,
    @ColumnInfo(defaultValue = "0") val synced: Boolean = false,
    @ColumnInfo(defaultValue = "0") val syncFailCount: Int = 0,
    val createdAt: Long,
    val updatedAt: Long
)
