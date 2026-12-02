package com.lifetrace.ai.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "gps_records",
    indices = [
        Index(value = ["recordId"], unique = true),
        Index(value = ["gpsTimestamp"]),
        Index(value = ["synced"]),
        Index(value = ["gpsTimestamp", "synced"]),
        Index(value = ["synced", "gpsTimestamp"]),
        Index(value = ["sessionId"]),
        Index(value = ["visitId"])
    ]
)
data class GpsRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Deterministic ID (see RecordIds). Unique => duplicate fixes are ignored. */
    val recordId: String,
    val latitude: Double,
    val longitude: Double,
    val accuracy: Float? = null,
    val speed: Float? = null,
    val altitude: Double? = null,
    val bearing: Float? = null,
    val batteryPercent: Int? = null,
    val provider: String? = null,
    val gpsTimestamp: Long,          // original device fix time, epoch millis UTC (never rewritten)
    val createdAt: Long,             // when we stored it, epoch millis UTC
    val synced: Boolean = false,
    val deviceId: String,
    // ---- added in DB v2 ----
    @ColumnInfo(defaultValue = "'GOOD'") val qualityFlag: String = "GOOD",
    val movementType: String? = null,
    val sessionId: String? = null,
    val visitId: String? = null,
    /** Device UTC offset (minutes) when the fix was recorded; lets exports recover local time. */
    val tzOffsetMinutes: Int? = null,
    @ColumnInfo(defaultValue = "0") val syncFailCount: Int = 0
)
