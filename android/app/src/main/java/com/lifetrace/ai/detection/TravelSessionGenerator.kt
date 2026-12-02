package com.lifetrace.ai.detection

import com.lifetrace.ai.domain.model.GpsPoint
import com.lifetrace.ai.tracking.SessionSnapshot
import com.lifetrace.ai.tracking.TrackingEngine

object TravelSessionGenerator {
    /** Replays fixes through the live engine and returns the final snapshot of each session. */
    fun generateAll(points: List<GpsPoint>, idSeed: String = "batch"): List<SessionSnapshot> {
        val engine = TrackingEngine(idSeed)
        val latest = LinkedHashMap<String, SessionSnapshot>()
        for (p in points) {
            engine.onFix(p).sessionEvents.forEach { latest[it.session.sessionId] = it.session }
        }
        return latest.values.toList()
    }
}
