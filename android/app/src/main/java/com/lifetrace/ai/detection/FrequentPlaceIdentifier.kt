package com.lifetrace.ai.detection

import com.lifetrace.ai.data.local.entity.VisitedPlaceEntity
import java.util.UUID

object FrequentPlaceIdentifier {
    private const val MERGE_RADIUS_M = 80.0

    /**
     * Merge a newly detected visit into an existing place or create Place N.
     */
    fun identifyOrCreate(
        existing: List<VisitedPlaceEntity>,
        lat: Double,
        lon: Double,
        visitDurationSeconds: Long,
        now: Long
    ): VisitedPlaceEntity {
        val match = existing.firstOrNull {
            StationaryDetector.haversineMeters(it.latitude, it.longitude, lat, lon) <= MERGE_RADIUS_M
        }
        return if (match != null) {
            match.copy(
                visitCount = match.visitCount + 1,
                totalDurationSeconds = match.totalDurationSeconds + visitDurationSeconds,
                lastVisitAt = now,
                updatedAt = now
            )
        } else {
            val nextNum = existing.size + 1
            VisitedPlaceEntity(
                placeId = UUID.randomUUID().toString(),
                name = "Place $nextNum",
                latitude = lat,
                longitude = lon,
                visitCount = 1,
                totalDurationSeconds = visitDurationSeconds,
                firstVisitAt = now,
                lastVisitAt = now,
                isUserNamed = false,
                createdAt = now,
                updatedAt = now
            )
        }
    }
}
