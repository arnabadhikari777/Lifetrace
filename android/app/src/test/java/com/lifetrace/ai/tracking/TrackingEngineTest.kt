package com.lifetrace.ai.tracking

import com.lifetrace.ai.detection.MovementType
import com.lifetrace.ai.domain.model.GpsPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackingEngineTest {

    // ---------- fix quality ----------

    @Test
    fun invalidCoordinates_areNotStored() {
        val e = TrackingEngine("d")
        assertEquals(FixQuality.INVALID, e.onFix(GpsPoint("a", Double.NaN, 10.0, 1000)).quality)
        assertFalse(e.onFix(GpsPoint("b", 95.0, 10.0, 2000)).store)
        assertFalse(e.onFix(GpsPoint("c", 0.0, 0.0, 3000)).store)
    }

    @Test
    fun lowAccuracyFix_isStoredButFlagged_andDoesNotAffectState() {
        val s = TrackSim()
        s.fix()
        val o = s.fix(accuracy = 500f)
        assertEquals(FixQuality.LOW_ACCURACY, o.quality)
        assertTrue("valid history must not be discarded", o.store)
    }

    @Test
    fun outOfOrderFix_isStoredButFlagged() {
        val s = TrackSim()
        s.fix()
        val old = s.all.last().copy(recordId = "late", timestampMs = s.t - 5000)
        val o = s.engine.onFix(old)
        assertEquals(FixQuality.OUT_OF_ORDER, o.quality)
        assertTrue(o.store)
    }

    @Test
    fun suddenJump_isFlagged_thenBackToNormal_noMovementCreated() {
        val s = TrackSim()
        s.stay(60)
        val o = s.fix(dtSec = 10, dLatM = 20_000.0, accuracy = 10f) // 2 km/s
        assertEquals(FixQuality.JUMP, o.quality)
        val next = s.fix(dtSec = -0 + 10, dLatM = -20_000.0 + 2.0, accuracy = 8f, speed = 0f)
        assertEquals(FixQuality.GOOD, next.quality)
        assertTrue(s.sessionEvents.isEmpty())
    }

    @Test
    fun relocationConfirmedByTwoConsistentFixes_promotesSuspect() {
        val s = TrackSim()
        s.stay(60)
        val a = s.fix(dtSec = 10, dLatM = 20_000.0, accuracy = 10f)
        assertEquals(FixQuality.JUMP, a.quality)
        val suspectId = s.all.last().recordId
        val b = s.fix(dtSec = 10, dLatM = 5.0, accuracy = 10f)
        assertEquals(FixQuality.GOOD, b.quality)
        assertEquals(listOf(suspectId), b.promotedRecordIds)
    }

    // ---------- movement classification ----------

    @Test
    fun oneNoisyFast_reading_doesNotChangeConfirmedState() {
        val s = TrackSim()
        s.stay(120)
        val o = s.fix(dtSec = 10, dLatM = 0.0, accuracy = 8f, speed = 15f)
        assertTrue(o.movement != MovementType.VEHICLE)
    }

    @Test
    fun walking_isClassifiedAfterHysteresis() {
        val s = TrackSim()
        s.move(120, 1.4)
        assertEquals(MovementType.WALKING, s.outs.last().movement)
    }

    @Test
    fun driving_isClassifiedAsVehicle() {
        val s = TrackSim()
        s.move(180, 12.0)
        assertEquals(MovementType.VEHICLE, s.outs.last().movement)
    }

    @Test
    fun noSpeedAndNoHistory_isUnknown_notInvented() {
        val s = TrackSim()
        val o = s.fix(speed = null)
        assertEquals(MovementType.UNKNOWN, o.movement)
    }

    @Test
    fun brieflyStoppedAtTrafficLight_staysVehicle() {
        val s = TrackSim()
        s.move(120, 12.0)
        s.stay(40)
        assertEquals(MovementType.VEHICLE, s.outs.last().movement)
    }

    // ---------- visits ----------

    @Test
    fun staying_fiveMinutes_createsOneVisit_withRealArrivalTime() {
        val s = TrackSim()
        val start = s.t + 10_000
        s.stay(600)
        val opened = s.visitEvents.filter { it.kind == EventKind.OPENED }
        assertEquals(1, opened.size)
        assertEquals(start, opened.first().visit.arrivalMs)
    }

    @Test
    fun gpsJitterWhileStationary_doesNotCreateMultipleVisits() {
        val s = TrackSim()
        s.stay(1800, jitterM = 12.0)
        assertEquals(1, s.visitEvents.filter { it.kind == EventKind.OPENED }.size)
    }

    @Test
    fun leavingClosesVisit_departureIsLastFixInsidePlace() {
        val s = TrackSim()
        s.stay(900)
        val lastInsideTs = s.t
        s.move(300, 1.5)
        val closed = s.visitsClosed()
        assertEquals(1, closed.size)
        // departure = last fix actually seen inside the place radius (a few fixes after we started walking)
        val dep = closed.first().departureMs!!
        assertTrue(dep >= lastInsideTs && dep <= lastInsideTs + 40_000)
        assertTrue(dep - closed.first().arrivalMs >= 800_000)
    }

    @Test
    fun shortExitAndReturn_doesNotSplitVisit() {
        val s = TrackSim()
        s.stay(600)
        s.fix(10, 70.0, 0.0, 8f, 1.2f)   // step outside (70 m), below far threshold
        s.fix(10, -70.0, 0.0, 8f, 1.2f)  // and back
        s.stay(300)
        assertEquals(1, s.visitEvents.filter { it.kind == EventKind.OPENED }.size)
        assertTrue(s.visitsClosed().isEmpty())
    }

    @Test
    fun shortStopUnderFiveMinutes_isNotAVisit() {
        val s = TrackSim()
        s.move(120, 1.4)
        s.stay(200)
        s.move(120, 1.4)
        assertTrue(s.visitEvents.isEmpty())
    }

    @Test
    fun repeatedStationaryReadings_areCoalesced_butVisitLastSeenAdvances() {
        val s = TrackSim()
        s.stay(600)
        val before = s.outs.size
        s.stay(300, stepSec = 10, jitterM = 1.0)
        val tail = s.outs.subList(before, s.outs.size)
        val skipped = tail.count { !it.store }
        assertTrue("expected some coalesced fixes, got $skipped", skipped > 10)
        val lastUpdate = s.visitEvents.last().visit
        assertTrue(lastUpdate.lastSeenMs >= s.t - 60_000)
    }

    @Test
    fun signalLossWhileStayingThenReturningSamePlace_keepsSingleVisit() {
        val s = TrackSim()
        s.stay(600)
        s.fix(dtSec = 900, dLatM = 3.0, speed = 0f)   // 15 min without fixes, same place
        s.stay(120)
        assertEquals(1, s.visitEvents.filter { it.kind == EventKind.OPENED }.size)
        assertTrue(s.visitsClosed().isEmpty())
    }

    @Test
    fun signalLossThenAppearingElsewhere_closesVisitAtLastSeenFix_notAtNewFix() {
        val s = TrackSim()
        s.stay(600)
        val lastSeen = s.t
        s.fix(dtSec = 3600, dLatM = 3000.0, accuracy = 10f)
        val closed = s.visitsClosed()
        assertEquals(1, closed.size)
        assertEquals(lastSeen, closed.first().departureMs)
    }

    // ---------- travel sessions ----------

    @Test
    fun leavingAPlaceAndDriving_createsSession_startingAtDeparture() {
        val s = TrackSim()
        s.stay(900)
        val departureTs = s.t
        s.move(300, 12.0)
        val opened = s.sessionEvents.filter { it.kind == EventKind.OPENED }
        assertEquals(1, opened.size)
        // start is the first fix of the movement trail: within a minute of the real departure
        assertTrue(Math.abs(opened.first().session.startMs - departureTs) <= 60_000)
    }

    @Test
    fun drivingThenStopping_closesSessionAtStopAnchor_withDistanceAndType() {
        val s = TrackSim()
        s.stay(600)
        s.move(300, 12.0)               // ~3.6 km
        val arrivalTs = s.t
        s.stay(900)
        val closed = s.sessionsClosed()
        assertEquals(1, closed.size)
        val c = closed.first()
        assertEquals("vehicle", c.movementType)
        assertTrue("distance ${c.distanceMeters}", c.distanceMeters in 3300.0..3900.0)
        assertTrue(c.endMs <= arrivalTs + 20_000)
        // origin visit + destination visit
        assertEquals(2, s.visitEvents.filter { it.kind == EventKind.OPENED }.size)
    }

    @Test
    fun walkingSession_isTypedWalking() {
        val s = TrackSim()
        s.stay(600)
        s.move(600, 1.4)
        s.stay(900)
        assertEquals("walking", s.sessionsClosed().first().movementType)
    }

    @Test
    fun shortGpsInterruptionDuringTravel_doesNotSplitSession() {
        val s = TrackSim()
        s.move(120, 12.0)
        s.fix(dtSec = 100, dLatM = 1200.0, accuracy = 8f, speed = 12f)  // 100 s gap, < 3 min
        s.move(120, 12.0)
        assertEquals(1, s.sessionEvents.filter { it.kind == EventKind.OPENED }.size)
        assertTrue(s.sessionsClosed().isEmpty())
    }

    @Test
    fun longGapDuringTravel_closesPartialSession_atLastSeenPoint() {
        val s = TrackSim()
        s.move(180, 12.0)
        val lastSeen = s.t
        s.fix(dtSec = 1200, dLatM = 14_000.0, accuracy = 10f, speed = 12f)
        val closed = s.sessionsClosed()
        assertEquals(1, closed.size)
        assertEquals(lastSeen, closed.first().endMs)
        // the unobserved 14 km gap must NOT be added to the distance
        assertTrue(closed.first().distanceMeters < 3000.0)
    }

    @Test
    fun singleOutlierWhileStationary_doesNotStartASession() {
        val s = TrackSim()
        s.stay(300)
        s.fix(dtSec = 10, dLatM = 90.0, accuracy = 60f)   // one wobble
        s.stay(300)
        assertTrue(s.sessionEvents.isEmpty())
    }

    // ---------- restore / interruption ----------

    @Test
    fun restoreWithOpenVisit_thenSamePlace_continuesSameVisit() {
        val s = TrackSim()
        s.stay(900)
        val open = s.visitEvents.last().visit
        val recent = s.all.takeLast(5)
        val e2 = TrackingEngine("test-device")
        e2.restore(recent, open, null)
        val p = recent.last().copy(recordId = "after", timestampMs = recent.last().timestampMs + 600_000)
        val out = e2.onFix(p)
        assertEquals(open.visitId, out.activeVisitId)
        assertTrue(out.visitEvents.none { it.kind == EventKind.CLOSED })
    }

    @Test
    fun restoreWithOpenVisit_thenFarAway_closesAtLastSeen() {
        val s = TrackSim()
        s.stay(900)
        val open = s.visitEvents.last().visit
        val e2 = TrackingEngine("test-device")
        e2.restore(s.all.takeLast(5), open, null)
        val last = s.all.last()
        val far = GpsPoint("far", last.latitude + 0.05, last.longitude, last.timestampMs + 7_200_000, 10f)
        val out = e2.onFix(far)
        val closed = out.visitEvents.first { it.kind == EventKind.CLOSED }.visit
        assertEquals(open.lastSeenMs, closed.departureMs)
    }

    @Test
    fun restoreWithOpenSession_laterGap_closesPartialSession() {
        val s = TrackSim()
        s.move(180, 12.0)
        val open = s.sessionEvents.last().session
        val e2 = TrackingEngine("test-device")
        e2.restore(s.all.takeLast(5), null, open)
        val last = s.all.last()
        val later = GpsPoint("later", last.latitude + 0.2, last.longitude, last.timestampMs + 3_600_000, 10f)
        val out = e2.onFix(later)
        assertTrue(out.sessionEvents.any { it.kind == EventKind.CLOSED && it.session.sessionId == open.sessionId })
    }

    @Test
    fun closeOpen_onStopTracking_closesVisitUsingOnlySeenData() {
        val s = TrackSim()
        s.stay(900)
        val seen = s.t
        val (ve, _) = s.engine.closeOpen()
        assertEquals(1, ve.size)
        assertEquals(seen, ve.first().visit.departureMs)
    }

    @Test
    fun ids_areDeterministic_soReplayIsIdempotent() {
        val a = TrackSim(); a.stay(900); a.move(300, 12.0)
        val b = TrackSim(); b.stay(900); b.move(300, 12.0)
        assertEquals(
            a.visitEvents.map { it.visit.visitId }.distinct(),
            b.visitEvents.map { it.visit.visitId }.distinct()
        )
        assertEquals(
            a.sessionEvents.map { it.session.sessionId }.distinct(),
            b.sessionEvents.map { it.session.sessionId }.distinct()
        )
    }

    @Test
    fun chronologicalOrderPreserved_inSnapshots() {
        val s = TrackSim()
        s.stay(900); s.move(300, 12.0); s.stay(900)
        val v = s.visitsClosed() + s.visitEvents.filter { it.kind == EventKind.OPENED }.map { it.visit }
        v.forEach { assertTrue(it.arrivalMs <= it.lastSeenMs) }
        s.sessionsClosed().forEach { assertTrue(it.startMs <= it.endMs) }
        assertNotNull(s.sessionsClosed().firstOrNull())
        assertNull(s.outs.first().activeSessionId)
    }
}
