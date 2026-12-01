package com.lifetrace.ai.detection

import com.lifetrace.ai.core.constants.AppConstants
import com.lifetrace.ai.data.local.entity.GpsRecordEntity

object VehicleMovementDetector {
    fun isVehicle(records: List<GpsRecordEntity>): Boolean {
        val speeds = records.mapNotNull { it.speed }.filter { it >= 0 }
        if (speeds.isEmpty()) return false
        return speeds.average() >= AppConstants.VEHICLE_SPEED_MIN_MPS
    }
}
