package com.lifetrace.ai.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "gps_records",
    indices = [
        Index(value = ["recordId"], unique = true),
        Index(value = ["gpsTimestamp"]),
        Index(value = ["synced"]),
        Index(value = ["gpsTimestamp", "synced"])
    ]
)
data class GpsRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val recordId: String,
    val latitude: Double,
    val longitude: Double,
    val accuracy: Float? = null,
    val speed: Float? = null,
    val altitude: Double? = null,
    val bearing: Float? = null,
    val batteryPercent: Int? = null,
    val provider: String? = null,
    val gpsTimestamp: Long,          // epoch millis UTC
    val createdAt: Long,             // epoch millis UTC
    val synced: Boolean = false,
    val deviceId: String
)
