package com.lifetrace.ai.detection

import com.lifetrace.ai.core.constants.AppConstants
import com.lifetrace.ai.data.local.entity.GpsRecordEntity

object WalkingDetector {
    fun isWalking(records: List<GpsRecordEntity>): Boolean {
        val speeds = records.mapNotNull { it.speed }.filter { it >= 0 }
        if (speeds.isEmpty()) return false
        val avg = speeds.average()
        return avg > 0.3 && avg <= AppConstants.WALKING_SPEED_MAX_MPS
    }
}
