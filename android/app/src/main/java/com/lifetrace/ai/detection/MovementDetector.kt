package com.lifetrace.ai.detection

import com.lifetrace.ai.core.constants.AppConstants
import com.lifetrace.ai.data.local.entity.GpsRecordEntity

enum class MovementType { STATIONARY, WALKING, VEHICLE, UNKNOWN }

object MovementDetector {
    fun classify(records: List<GpsRecordEntity>): MovementType {
        if (records.isEmpty()) return MovementType.UNKNOWN
        if (StationaryDetector.isStationary(records)) return MovementType.STATIONARY
        val speeds = records.mapNotNull { it.speed }.filter { it >= 0 }
        if (speeds.isEmpty()) return MovementType.UNKNOWN
        val avg = speeds.average().toFloat()
        return when {
            avg < AppConstants.WALKING_SPEED_MAX_MPS -> MovementType.WALKING
            avg >= AppConstants.VEHICLE_SPEED_MIN_MPS -> MovementType.VEHICLE
            else -> MovementType.UNKNOWN
        }
    }
}
