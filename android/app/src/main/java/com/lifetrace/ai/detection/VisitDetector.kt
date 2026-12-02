package com.lifetrace.ai.detection

import com.lifetrace.ai.domain.model.GpsPoint
import com.lifetrace.ai.tracking.EventKind
import com.lifetrace.ai.tracking.TrackingEngine
import com.lifetrace.ai.tracking.VisitSnapshot

data class DetectedVisit(
    val visitId: String,
    val latitude: Double,
    val longitude: Double,
    val arrivalTime: Long,
    val departureTime: Long?,
    val durationMs: Long?
)

/**
 * Batch helper: replays chronological fixes through the same engine used live, so
 * back-fill / analysis and live tracking can never disagree.
 */
object VisitDetector {
    fun detectAll(points: List<GpsPoint>, idSeed: String = "batch"): List<DetectedVisit> {
        val engine = TrackingEngine(idSeed)
        val latest = LinkedHashMap<String, VisitSnapshot>()
        for (p in points) {
            engine.onFix(p).visitEvents.forEach { latest[it.visit.visitId] = it.visit }
        }
        return latest.values.map {
            val dep = it.departureMs
            DetectedVisit(
                it.visitId, it.latitude, it.longitude, it.arrivalMs, dep,
                (dep ?: it.lastSeenMs) - it.arrivalMs
            )
        }
    }

    fun detect(points: List<GpsPoint>): DetectedVisit? = detectAll(points).lastOrNull()
}
