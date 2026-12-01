package com.lifetrace.ai.detection

import com.lifetrace.ai.core.constants.AppConstants
import com.lifetrace.ai.data.local.entity.GpsRecordEntity
import kotlin.math.*

object StationaryDetector {
    /**
     * Returns true when the device has remained within STATIONARY_RADIUS_M
     * for at least STATIONARY_DURATION_MS based on the given chronological records.
     */
    fun isStationary(records: List<GpsRecordEntity>): Boolean {
        if (records.size < 3) return false
        val latest = records.last()
        val windowStart = latest.gpsTimestamp - AppConstants.STATIONARY_DURATION_MS
        val window = records.filter { it.gpsTimestamp >= windowStart }
        if (window.size < 3) return false
        val centerLat = window.map { it.latitude }.average()
        val centerLon = window.map { it.longitude }.average()
        return window.all {
            haversineMeters(centerLat, centerLon, it.latitude, it.longitude) <=
                AppConstants.STATIONARY_RADIUS_M + (it.accuracy?.toDouble() ?: 20.0)
        }
    }

    fun haversineMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        return 2 * r * asin(sqrt(a))
    }
}
