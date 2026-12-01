package com.lifetrace.ai.detection

import com.lifetrace.ai.core.constants.AppConstants
import com.lifetrace.ai.data.local.entity.GpsRecordEntity
import java.util.UUID

data class DetectedVisit(
    val visitId: String = UUID.randomUUID().toString(),
    val latitude: Double,
    val longitude: Double,
    val arrivalTime: Long,
    val departureTime: Long? = null,
    val durationMs: Long? = null,
    val confidence: Float = 0.8f
)

object VisitDetector {
    /**
     * Detects a visit when the device stays within radius for STATIONARY_DURATION_MS.
     * Returns null if no meaningful visit is found in the window.
     */
    fun detect(records: List<GpsRecordEntity>): DetectedVisit? {
        if (records.size < 5) return null
        if (!StationaryDetector.isStationary(records)) return null
        val windowStart = records.last().gpsTimestamp - AppConstants.STATIONARY_DURATION_MS
        val window = records.filter { it.gpsTimestamp >= windowStart }
        if (window.isEmpty()) return null
        val lat = window.map { it.latitude }.average()
        val lon = window.map { it.longitude }.average()
        val arrival = window.first().gpsTimestamp
        val departure = window.last().gpsTimestamp
        return DetectedVisit(
            latitude = lat,
            longitude = lon,
            arrivalTime = arrival,
            departureTime = departure,
            durationMs = departure - arrival
        )
    }
}
