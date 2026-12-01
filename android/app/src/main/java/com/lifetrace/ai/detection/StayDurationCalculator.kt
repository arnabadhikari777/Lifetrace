package com.lifetrace.ai.detection

object StayDurationCalculator {
    fun durationSeconds(arrivalMs: Long, departureMs: Long?): Long {
        if (departureMs == null || departureMs < arrivalMs) return 0
        return (departureMs - arrivalMs) / 1000
    }
}
