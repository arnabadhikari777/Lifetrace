package com.lifetrace.ai.detection

import com.lifetrace.ai.core.constants.AppConstants
import com.lifetrace.ai.domain.model.GpsPoint
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

object StationaryDetector {
    /**
     * True when the latest fixes stayed within STATIONARY_RADIUS_M (+ accuracy) of their
     * centre for at least STATIONARY_DURATION_MS. Needs real elapsed time: three fixes
     * a few seconds apart are NOT enough.
     */
    fun isStationary(points: List<GpsPoint>): Boolean {
        if (points.size < 3) return false
        val latest = points.last()
        val windowStart = latest.timestampMs - AppConstants.STATIONARY_DURATION_MS
        val window = points.filter { it.timestampMs >= windowStart }
        if (window.size < 3) return false
        if (window.last().timestampMs - window.first().timestampMs <
            AppConstants.STATIONARY_DURATION_MS * 0.9
        ) return false
        val centerLat = window.map { it.latitude }.average()
        val centerLon = window.map { it.longitude }.average()
        return window.all {
            haversineMeters(centerLat, centerLon, it.latitude, it.longitude) <=
                AppConstants.STATIONARY_RADIUS_M + minOf(it.accuracy?.toDouble() ?: 20.0, 50.0)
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
