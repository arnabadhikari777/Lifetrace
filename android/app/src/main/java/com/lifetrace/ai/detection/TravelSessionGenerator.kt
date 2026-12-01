package com.lifetrace.ai.detection

import com.lifetrace.ai.data.local.entity.GpsRecordEntity
import com.lifetrace.ai.data.local.entity.TravelSessionEntity
import java.util.UUID

object TravelSessionGenerator {
    /**
     * Groups a chronological list of GPS points into a travel session
     * when movement is detected (not stationary).
     */
    fun generate(records: List<GpsRecordEntity>, now: Long = System.currentTimeMillis()): TravelSessionEntity? {
        if (records.size < 2) return null
        val movement = MovementDetector.classify(records)
        if (movement == MovementType.STATIONARY) return null

        val first = records.first()
        val last = records.last()
        var distance = 0.0
        for (i in 1 until records.size) {
            distance += StationaryDetector.haversineMeters(
                records[i - 1].latitude, records[i - 1].longitude,
                records[i].latitude, records[i].longitude
            )
        }
        return TravelSessionEntity(
            sessionId = UUID.randomUUID().toString(),
            startLatitude = first.latitude,
            startLongitude = first.longitude,
            endLatitude = last.latitude,
            endLongitude = last.longitude,
            startTime = first.gpsTimestamp,
            endTime = last.gpsTimestamp,
            durationSeconds = (last.gpsTimestamp - first.gpsTimestamp) / 1000,
            distanceMeters = distance,
            movementType = movement.name.lowercase(),
            pointCount = records.size,
            isComplete = true,
            createdAt = now,
            updatedAt = now
        )
    }
}
