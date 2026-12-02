package com.lifetrace.ai.tracking

import com.lifetrace.ai.core.constants.AppConstants as C
import com.lifetrace.ai.detection.MovementDetector
import com.lifetrace.ai.detection.MovementType
import com.lifetrace.ai.detection.StationaryDetector.haversineMeters
import com.lifetrace.ai.domain.model.GpsPoint
import java.util.UUID
import kotlin.math.max
import kotlin.math.min

/**
 * Pure, framework-free state machine that turns a stream of GPS fixes into
 * movement states, visits and travel sessions.
 *
 * It performs NO I/O. The caller (TrackingRepository) persists the returned events in
 * one database transaction together with the fix itself.
 *
 * Design rules (see docs):
 *  - Every structurally valid fix is kept; poor fixes are only *flagged* and excluded from analysis.
 *  - One inaccurate reading never proves movement: sessions need real displacement over several fixes.
 *  - Movement state changes use hysteresis (N consecutive agreeing readings).
 *  - Times always come from the fixes themselves. A visit's departure is the last fix seen
 *    inside the place; a session's end is the last/stop fix. Nothing is extrapolated.
 *  - IDs are deterministic (seed + start time) so replays / retries are idempotent.
 *
 * Not thread-safe; callers serialise access.
 */
class TrackingEngine(private val idSeed: String) {

    // ---------- internal state ----------
    private var lastGood: GpsPoint? = null
    private var suspect: GpsPoint? = null
    private val speeds = ArrayDeque<Double?>()

    private var confirmed = MovementType.UNKNOWN
    private var cand = MovementType.UNKNOWN
    private var candCount = 0
    private var candSince = 0L

    private class Cluster(first: GpsPoint) {
        var lat = first.latitude
        var lon = first.longitude
        var n = 1
        val anchor: GpsPoint = first
        val startTs = first.timestampMs
        var accSum = (first.accuracy ?: 0f).toDouble()
        var accN = if (first.accuracy != null) 1 else 0
        fun add(p: GpsPoint) {
            n++
            lat += (p.latitude - lat) / n
            lon += (p.longitude - lon) / n
            if (p.accuracy != null) { accSum += p.accuracy; accN++ }
        }
    }

    private class VisitState(
        val id: String, val arrivalMs: Long, var lat: Double, var lon: Double,
        var lastSeenMs: Long, var lastInside: GpsPoint, var pointCount: Int,
        var accSum: Double, var accN: Int
    ) {
        var lastEmitMs = lastSeenMs
    }

    private class Stats(
        var distance: Double = 0.0, var points: Int = 0,
        var walkMs: Long = 0, var vehMs: Long = 0, var otherMs: Long = 0
    ) {
        fun copy() = Stats(distance, points, walkMs, vehMs, otherMs)
    }

    private class SessionState(val id: String, val start: GpsPoint, var last: GpsPoint, val stats: Stats) {
        var lastEmitMs = last.timestampMs
    }

    private var cluster: Cluster? = null
    private var visit: VisitState? = null
    private var exitStartMs: Long? = null
    private var exitCount = 0

    private val trail = ArrayList<GpsPoint>()
    private var session: SessionState? = null
    private var clusterStatsSnapshot: Stats? = null
    private var clusterAnchorForSession: GpsPoint? = null

    private var lastStored: GpsPoint? = null

    // ---------- restore ----------

    /**
     * Rebuild state after process death / service restart.
     * [recentGoodFixes] must be chronological and strictly newer than the end of the last closed
     * visit / session. Open snapshots take precedence.
     */
    fun restore(recentGoodFixes: List<GpsPoint>, openVisit: VisitSnapshot?, openSession: SessionSnapshot?) {
        resetState()
        lastGood = recentGoodFixes.lastOrNull()
        lastStored = lastGood
        if (openVisit != null) {
            val seed = lastGood ?: GpsPoint("restore", openVisit.latitude, openVisit.longitude, openVisit.lastSeenMs)
            visit = VisitState(
                openVisit.visitId, openVisit.arrivalMs, openVisit.latitude, openVisit.longitude,
                openVisit.lastSeenMs, seed, openVisit.pointCount,
                (openVisit.meanAccuracy ?: 0f).toDouble() * openVisit.pointCount,
                if (openVisit.meanAccuracy != null) openVisit.pointCount else 0
            )
            val c = Cluster(GpsPoint("restore", openVisit.latitude, openVisit.longitude, openVisit.arrivalMs))
            c.n = max(openVisit.pointCount, 3)
            cluster = c
            confirmed = MovementType.STATIONARY
        } else if (openSession != null) {
            val startPt = GpsPoint("restore-start", openSession.startLatitude, openSession.startLongitude, openSession.startMs)
            val endPt = lastGood
                ?: GpsPoint("restore-end", openSession.endLatitude, openSession.endLongitude, openSession.endMs)
            session = SessionState(
                openSession.sessionId, startPt, endPt,
                Stats(openSession.distanceMeters, openSession.pointCount)
            )
            trail.add(startPt)
        } else {
            // Replay only what can still form a not-yet-confirmed stop; events are discarded.
            val saved = lastGood
            lastGood = null
            for (f in recentGoodFixes) onFix(f)
            if (lastGood == null) lastGood = saved
            lastStored = saved
        }
    }

    private fun resetState() {
        lastGood = null; suspect = null; speeds.clear()
        confirmed = MovementType.UNKNOWN; cand = MovementType.UNKNOWN; candCount = 0; candSince = 0
        cluster = null; visit = null; exitStartMs = null; exitCount = 0
        trail.clear(); session = null; clusterStatsSnapshot = null; clusterAnchorForSession = null
        lastStored = null
    }

    // ---------- main entry ----------

    fun onFix(p: GpsPoint): EngineOutput {
        val visitEvents = ArrayList<VisitEvent>()
        val sessionEvents = ArrayList<SessionEvent>()
        val promoted = ArrayList<String>()

        if (!validCoordinates(p)) {
            return EngineOutput(FixQuality.INVALID, false, confirmed)
        }
        val lg = lastGood
        if (lg != null && p.timestampMs <= lg.timestampMs) {
            return EngineOutput(FixQuality.OUT_OF_ORDER, true, confirmed)
        }
        if ((p.accuracy ?: 0f) > C.MAX_ACCEPTABLE_ACCURACY_M) {
            return EngineOutput(FixQuality.LOW_ACCURACY, true, confirmed)
        }

        var relocation: GpsPoint? = null
        if (lg != null) {
            val dtSec = (p.timestampMs - lg.timestampMs) / 1000.0
            val d = haversineMeters(lg.latitude, lg.longitude, p.latitude, p.longitude)
            val tolerance = (lg.accuracy ?: 20f) + (p.accuracy ?: 20f) + 50.0
            val implied = d / dtSec
            if (d > tolerance && implied > C.MAX_PLAUSIBLE_SPEED_MPS) {
                val s = suspect
                if (s != null && p.timestampMs > s.timestampMs &&
                    haversineMeters(s.latitude, s.longitude, p.latitude, p.longitude) <= C.JUMP_CONFIRM_RADIUS_M
                ) {
                    // two consecutive fixes agree on the new place: a real relocation, not a glitch
                    relocation = s
                    suspect = null
                } else {
                    suspect = p
                    return EngineOutput(FixQuality.JUMP, true, confirmed)
                }
            } else {
                suspect = null
            }
        }

        if (relocation != null) {
            promoted += relocation.recordId
            processGood(relocation, true, visitEvents, sessionEvents)
        }
        val inside = processGood(p, false, visitEvents, sessionEvents)

        val v = visit
        val store = decideStore(p, v, inside, visitEvents)
        if (store) lastStored = p

        return EngineOutput(
            quality = FixQuality.GOOD,
            store = store,
            movement = if (v != null && inside) MovementType.STATIONARY else confirmed,
            promotedRecordIds = promoted,
            visitEvents = visitEvents,
            sessionEvents = sessionEvents,
            activeVisitId = if (v != null && inside) v.id else null,
            activeSessionId = session?.id
        )
    }

    /** Called when the user stops tracking: close what is open using only already-seen data. */
    fun closeOpen(): Pair<List<VisitEvent>, List<SessionEvent>> {
        val ve = ArrayList<VisitEvent>()
        val se = ArrayList<SessionEvent>()
        closeVisit(ve)
        val lg = lastGood
        if (session != null && lg != null) closeSession(se, null)
        cluster = null; trail.clear(); speeds.clear()
        clusterStatsSnapshot = null; clusterAnchorForSession = null
        confirmed = MovementType.UNKNOWN; cand = MovementType.UNKNOWN; candCount = 0
        lastGood = null; suspect = null
        return ve to se
    }

    // ---------- core processing ----------

    /** Returns true when the fix lies inside the current stationary cluster. */
    private fun processGood(
        p: GpsPoint, forceBreak: Boolean,
        ve: MutableList<VisitEvent>, se: MutableList<SessionEvent>
    ): Boolean {
        val lg = lastGood
        val gap = lg != null && (p.timestampMs - lg.timestampMs > C.SIGNAL_GAP_MS)
        val broken = forceBreak || gap
        if (broken && lg != null) handleBreak(lg, p, forceBreak, ve, se)

        // --- speed estimate + hysteresis ---
        val instant = instantSpeed(p, lg, broken)
        if (broken) speeds.clear()
        speeds.addLast(instant)
        while (speeds.size > 5) speeds.removeFirst()
        val known = speeds.filterNotNull().sorted()
        val smoothed = if (known.isEmpty()) null else known[known.size / 2]
        updateState(MovementDetector.classifySpeed(smoothed), p.timestampMs)

        // --- trail / session accumulation (before cluster logic so the anchor is included) ---
        accumulate(p, se)
        maybeOpenSession(p, se)

        // --- stationary cluster / visit ---
        var inside = false
        val c = cluster
        if (c == null) {
            startCluster(p)
        } else {
            val d = haversineMeters(c.lat, c.lon, p.latitude, p.longitude)
            val radius = C.STATIONARY_RADIUS_M + min(p.accuracy ?: 20f, 50f)
            if (d <= radius) {
                inside = true
                c.add(p)
                exitStartMs = null; exitCount = 0
                val v = visit
                if (v == null) {
                    if (p.timestampMs - c.startTs >= C.STATIONARY_DURATION_MS && c.n >= 3) {
                        openVisit(c, p, ve, se)
                    } else if (session != null &&
                        p.timestampMs - c.startTs >= C.TRAVEL_STOP_END_MS && c.n >= 2
                    ) {
                        closeSession(se, clusterStatsSnapshot, clusterAnchorForSession)
                    }
                } else {
                    updateVisit(v, c, p, ve)
                }
            } else if (visit != null) {
                inside = handleVisitExit(p, d, ve)
            } else {
                startCluster(p)
            }
        }

        lastGood = p
        return inside
    }

    private fun handleBreak(
        lg: GpsPoint, p: GpsPoint, forced: Boolean,
        ve: MutableList<VisitEvent>, se: MutableList<SessionEvent>
    ) {
        val v = visit
        val c = cluster
        if (v != null && c != null) {
            val d = haversineMeters(c.lat, c.lon, p.latitude, p.longitude)
            val stillThere = !forced && d <= C.STATIONARY_RADIUS_M + min(p.accuracy ?: 20f, 50f)
            if (!stillThere) {
                // Left (or unknown where): close at the last fix actually seen inside the place.
                closeVisit(ve)
                cluster = null
                trail.clear()
            }
        }
        val gapMs = p.timestampMs - lg.timestampMs
        if (session != null && (forced || gapMs > C.TRAVEL_MAX_GAP_MS)) {
            closeSession(se, null)
            trail.clear()
        }
        if (visit == null) {
            if (session == null) trail.clear()
            if (gapMs > C.SIGNAL_GAP_MS) {
                cluster = null
                clusterStatsSnapshot = null
                clusterAnchorForSession = null
            }
        }
    }

    private fun instantSpeed(p: GpsPoint, lg: GpsPoint?, broken: Boolean): Double? {
        val s = p.speed
        if (s != null && s >= 0f && (p.accuracy ?: 0f) <= 50f) return s.toDouble()
        if (lg == null || broken) return null
        val dt = (p.timestampMs - lg.timestampMs) / 1000.0
        if (dt <= 0) return null
        val d = haversineMeters(lg.latitude, lg.longitude, p.latitude, p.longitude)
        val noise = min(0.5 * ((lg.accuracy ?: 20f) + (p.accuracy ?: 20f)), 25.0)
        return max(0.0, d - noise) / dt
    }

    private fun updateState(inst: MovementType, t: Long) {
        if (inst == confirmed) {
            cand = inst; candCount = 0; candSince = t
            return
        }
        if (inst != cand) { cand = inst; candCount = 1; candSince = t } else candCount++
        val leavingVehicle = confirmed == MovementType.VEHICLE
        val ok = if (leavingVehicle) {
            t - candSince >= C.VEHICLE_EXIT_HOLD_MS && candCount >= 2
        } else {
            candCount >= C.HYSTERESIS_COUNT
        }
        if (ok) { confirmed = inst; cand = inst; candCount = 0 }
    }

    // ---------- trail / sessions ----------

    private fun accumulate(p: GpsPoint, se: MutableList<SessionEvent>) {
        val s = session
        if (s != null) {
            val dt = p.timestampMs - s.last.timestampMs
            if (dt in 1..C.TRAVEL_MAX_GAP_MS) {
                val d = haversineMeters(s.last.latitude, s.last.longitude, p.latitude, p.longitude)
                val noiseGate = max(3.0, 0.25 * ((s.last.accuracy ?: 20f) + (p.accuracy ?: 20f)))
                if (d >= noiseGate) s.stats.distance += d
                when (confirmed) {
                    MovementType.WALKING -> s.stats.walkMs += dt
                    MovementType.VEHICLE -> s.stats.vehMs += dt
                    else -> s.stats.otherMs += dt
                }
            }
            s.stats.points++
            s.last = p
            if (p.timestampMs - s.lastEmitMs >= 30_000) {
                s.lastEmitMs = p.timestampMs
                se += SessionEvent(EventKind.UPDATED, snapshot(s, false))
            }
            return
        }
        if (visit != null) return
        if (confirmed == MovementType.STATIONARY) {
            // While stationary only keep the last minute: that is enough to cover the lag until
            // hysteresis confirms movement, without letting old drift accumulate as "travel".
            val cutoff = p.timestampMs - 60_000
            while (trail.isNotEmpty() && trail.first().timestampMs < cutoff) trail.removeAt(0)
        }
        trail.add(p)
        if (trail.size > 200) trail.removeAt(0)
    }

    private fun maybeOpenSession(p: GpsPoint, se: MutableList<SessionEvent>) {
        if (session != null || visit != null || trail.size < 2) return
        if (confirmed == MovementType.STATIONARY) return
        val start = trail.first()
        val displacement = haversineMeters(start.latitude, start.longitude, p.latitude, p.longitude)
        val needed = if (confirmed == MovementType.UNKNOWN) C.TRAVEL_MIN_DISTANCE_M * 2 else C.TRAVEL_MIN_DISTANCE_M
        if (displacement < needed) return

        val stats = Stats()
        for (i in 1 until trail.size) {
            val a = trail[i - 1]; val b = trail[i]
            if (b.timestampMs - a.timestampMs > C.TRAVEL_MAX_GAP_MS) continue
            val d = haversineMeters(a.latitude, a.longitude, b.latitude, b.longitude)
            if (d >= max(3.0, 0.25 * ((a.accuracy ?: 20f) + (b.accuracy ?: 20f)))) stats.distance += d
            val dt = b.timestampMs - a.timestampMs
            when (confirmed) {
                MovementType.WALKING -> stats.walkMs += dt
                MovementType.VEHICLE -> stats.vehMs += dt
                else -> stats.otherMs += dt
            }
        }
        stats.points = trail.size
        val s = SessionState(id("session", start.timestampMs), start, p, stats)
        session = s
        se += SessionEvent(EventKind.OPENED, snapshot(s, false))
    }

    private fun closeSession(
        se: MutableList<SessionEvent>, trimStats: Stats?, endPt: GpsPoint? = null
    ) {
        val s = session ?: return
        val stats = trimStats ?: s.stats
        val last = endPt ?: s.last
        val snap = SessionSnapshot(
            sessionId = s.id,
            startLatitude = s.start.latitude, startLongitude = s.start.longitude, startMs = s.start.timestampMs,
            endLatitude = last.latitude, endLongitude = last.longitude, endMs = last.timestampMs,
            distanceMeters = stats.distance, pointCount = stats.points,
            movementType = movementLabel(stats), closed = true
        )
        se += SessionEvent(EventKind.CLOSED, snap)
        session = null
        clusterStatsSnapshot = null
        clusterAnchorForSession = null
    }

    private fun snapshot(s: SessionState, closed: Boolean) = SessionSnapshot(
        s.id, s.start.latitude, s.start.longitude, s.start.timestampMs,
        s.last.latitude, s.last.longitude, s.last.timestampMs,
        s.stats.distance, s.stats.points, movementLabel(s.stats), closed
    )

    private fun movementLabel(st: Stats): String {
        val moving = st.walkMs + st.vehMs + st.otherMs
        if (moving <= 0) return "unknown"
        val veh = st.vehMs.toDouble() / moving
        val walk = st.walkMs.toDouble() / moving
        return when {
            veh >= 0.7 -> "vehicle"
            walk >= 0.7 -> "walking"
            veh + walk >= 0.5 -> "mixed"
            else -> "unknown"
        }
    }

    // ---------- clusters / visits ----------

    private fun startCluster(p: GpsPoint) {
        cluster = Cluster(p)
        val s = session
        clusterStatsSnapshot = s?.stats?.copy()
        clusterAnchorForSession = if (s != null) p else null
    }

    private fun openVisit(c: Cluster, p: GpsPoint, ve: MutableList<VisitEvent>, se: MutableList<SessionEvent>) {
        if (session != null) closeSession(se, clusterStatsSnapshot, clusterAnchorForSession)
        val v = VisitState(
            id("visit", c.startTs), c.startTs, c.lat, c.lon, p.timestampMs, p, c.n, c.accSum, c.accN
        )
        visit = v
        trail.clear()
        ve += VisitEvent(EventKind.OPENED, snapshot(v, false, null))
    }

    private fun updateVisit(v: VisitState, c: Cluster, p: GpsPoint, ve: MutableList<VisitEvent>) {
        v.lastSeenMs = p.timestampMs
        v.lastInside = p
        v.pointCount++
        v.lat = c.lat; v.lon = c.lon
        if (p.accuracy != null) { v.accSum += p.accuracy; v.accN++ }
        if (p.timestampMs - v.lastEmitMs >= 30_000) {
            v.lastEmitMs = p.timestampMs
            ve += VisitEvent(EventKind.UPDATED, snapshot(v, false, null))
        }
    }

    /** @return whether this fix still counts as "inside" (false once departure is confirmed or pending). */
    private fun handleVisitExit(p: GpsPoint, d: Double, ve: MutableList<VisitEvent>): Boolean {
        val v = visit ?: return false
        if (exitStartMs == null) { exitStartMs = p.timestampMs; exitCount = 1 } else exitCount++
        val far = d > C.STATIONARY_RADIUS_M * C.DEPARTURE_FAR_FACTOR && (p.accuracy ?: 0f) <= 50f
        val confirmedExit = far ||
            (p.timestampMs - (exitStartMs ?: p.timestampMs) >= C.DEPARTURE_CONFIRM_MS && exitCount >= 2)
        if (confirmedExit) {
            val departure = v.lastInside
            closeVisit(ve)
            trail.clear()
            trail.add(departure)
            trail.add(p)
            startCluster(p)
        }
        return false
    }

    private fun closeVisit(ve: MutableList<VisitEvent>) {
        val v = visit ?: return
        ve += VisitEvent(EventKind.CLOSED, snapshot(v, true, v.lastSeenMs))
        visit = null
        exitStartMs = null; exitCount = 0
    }

    private fun snapshot(v: VisitState, closed: Boolean, departure: Long?) = VisitSnapshot(
        v.id, v.lat, v.lon, v.arrivalMs, v.lastSeenMs, departure, v.pointCount,
        if (v.accN > 0) (v.accSum / v.accN).toFloat() else null, closed
    )

    // ---------- storage thinning ----------

    private fun decideStore(p: GpsPoint, v: VisitState?, inside: Boolean, ve: List<VisitEvent>): Boolean {
        if (ve.any { it.kind == EventKind.OPENED || it.kind == EventKind.CLOSED }) return true
        val ls = lastStored ?: return true
        if (v != null && inside && exitStartMs == null) {
            val moved = haversineMeters(ls.latitude, ls.longitude, p.latitude, p.longitude)
            if (moved <= C.STATIONARY_STORE_MOVE_M &&
                p.timestampMs - ls.timestampMs < C.STATIONARY_MIN_STORE_INTERVAL_MS
            ) return false
        }
        return true
    }

    // ---------- helpers ----------

    private fun validCoordinates(p: GpsPoint): Boolean =
        !p.latitude.isNaN() && !p.longitude.isNaN() &&
            p.latitude in -90.0..90.0 && p.longitude in -180.0..180.0 &&
            !(p.latitude == 0.0 && p.longitude == 0.0)

    private fun id(kind: String, ms: Long): String =
        UUID.nameUUIDFromBytes("$idSeed|$kind|$ms".toByteArray()).toString()
}
