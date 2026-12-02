package com.lifetrace.ai.tracking

import com.lifetrace.ai.domain.model.GpsPoint

/** Test helper that generates realistic synthetic fixes. 1e-5 deg lat ~ 1.11 m. */
class TrackSim(var t: Long = 1_700_000_000_000L, var lat: Double = 22.5726, var lon: Double = 88.3639) {
    private var n = 0
    val engine = TrackingEngine("test-device")
    val all = ArrayList<GpsPoint>()
    val outs = ArrayList<EngineOutput>()
    val visitEvents = ArrayList<VisitEvent>()
    val sessionEvents = ArrayList<SessionEvent>()

    fun fix(
        dtSec: Long = 10, dLatM: Double = 0.0, dLonM: Double = 0.0,
        accuracy: Float? = 8f, speed: Float? = null
    ): EngineOutput {
        t += dtSec * 1000
        lat += dLatM / 111_000.0
        lon += dLonM / (111_000.0 * Math.cos(Math.toRadians(lat)))
        return put(GpsPoint("r${n++}", lat, lon, t, accuracy, speed))
    }

    fun put(p: GpsPoint): EngineOutput {
        all += p
        val o = engine.onFix(p)
        outs += o
        visitEvents += o.visitEvents
        sessionEvents += o.sessionEvents
        return o
    }

    /** Stay (near) still for [seconds], one fix every [stepSec], with small jitter. */
    fun stay(seconds: Int, stepSec: Int = 10, jitterM: Double = 3.0) {
        var e = 0
        while (e < seconds) {
            val j = if (n % 2 == 0) jitterM else -jitterM
            fix(stepSec.toLong(), j, -j, 8f, 0f)
            e += stepSec
        }
    }

    /** Move north at [mps] for [seconds]. */
    fun move(seconds: Int, mps: Double, stepSec: Int = 10, withSpeed: Boolean = true) {
        var e = 0
        while (e < seconds) {
            fix(stepSec.toLong(), mps * stepSec, 0.0, 8f, if (withSpeed) mps.toFloat() else null)
            e += stepSec
        }
    }

    fun visitsClosed() = visitEvents.filter { it.kind == EventKind.CLOSED }.map { it.visit }
    fun sessionsClosed() = sessionEvents.filter { it.kind == EventKind.CLOSED }.map { it.session }
}
