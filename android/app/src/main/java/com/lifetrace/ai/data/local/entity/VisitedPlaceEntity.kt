package com.lifetrace.ai.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "visited_places",
    indices = [
        Index(value = ["placeId"], unique = true),
        Index(value = ["synced"])
    ]
)
data class VisitedPlaceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val placeId: String,
    val name: String = "Place",
    val latitude: Double,
    val longitude: Double,
    val radiusMeters: Float = 50f,
    val visitCount: Int = 0,
    val totalDurationSeconds: Long = 0,
    val firstVisitAt: Long? = null,
    val lastVisitAt: Long? = null,
    val isUserNamed: Boolean = false,
    val createdAt: Long,
    val updatedAt: Long,
    // ---- added in DB v2 ----
    @ColumnInfo(defaultValue = "0") val synced: Boolean = false,
    @ColumnInfo(defaultValue = "0") val syncFailCount: Int = 0
)
