package com.lifetrace.ai.detection

import com.lifetrace.ai.domain.model.GpsPoint

object WalkingDetector {
    fun isWalking(points: List<GpsPoint>): Boolean {
        val speeds = points.mapNotNull { it.speed }.filter { it >= 0 }
        if (speeds.isEmpty()) return false
        return MovementDetector.classifySpeed(speeds.average()) == MovementType.WALKING
    }
}
