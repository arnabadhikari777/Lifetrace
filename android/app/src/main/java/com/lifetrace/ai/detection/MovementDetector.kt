package com.lifetrace.ai.detection

import com.lifetrace.ai.core.constants.AppConstants
import com.lifetrace.ai.domain.model.GpsPoint

enum class MovementType { STATIONARY, WALKING, VEHICLE, UNKNOWN }

object MovementDetector {
    /** Classifies a single (already smoothed) speed. null speed => UNKNOWN, never guessed. */
    fun classifySpeed(speedMps: Double?): MovementType = when {
        speedMps == null || speedMps.isNaN() -> MovementType.UNKNOWN
        speedMps < AppConstants.STATIONARY_SPEED_MPS -> MovementType.STATIONARY
        speedMps < AppConstants.WALKING_SPEED_MAX_MPS -> MovementType.WALKING
        speedMps < AppConstants.VEHICLE_SPEED_MIN_MPS -> MovementType.UNKNOWN
        else -> MovementType.VEHICLE
    }

    /** Coarse classification of a window of fixes (used for backfill / analysis helpers). */
    fun classify(points: List<GpsPoint>): MovementType {
        if (points.isEmpty()) return MovementType.UNKNOWN
        if (StationaryDetector.isStationary(points)) return MovementType.STATIONARY
        val speeds = points.mapNotNull { it.speed }.filter { it >= 0 }.map { it.toDouble() }.sorted()
        if (speeds.isEmpty()) return MovementType.UNKNOWN
        val median = speeds[speeds.size / 2]
        return classifySpeed(median)
    }
}
