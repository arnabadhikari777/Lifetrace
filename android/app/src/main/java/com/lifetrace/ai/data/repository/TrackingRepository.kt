package com.lifetrace.ai.data.repository

import androidx.room.withTransaction
import com.lifetrace.ai.data.local.dao.GpsRecordDao
import com.lifetrace.ai.data.local.dao.PlaceVisitDao
import com.lifetrace.ai.data.local.dao.RouteDao
import com.lifetrace.ai.data.local.dao.TravelSessionDao
import com.lifetrace.ai.data.local.dao.VisitedPlaceDao
import com.lifetrace.ai.data.local.database.LifeTraceDatabase
import com.lifetrace.ai.data.local.entity.GpsRecordEntity
import com.lifetrace.ai.data.local.entity.PlaceVisitEntity
import com.lifetrace.ai.data.local.entity.RouteEntity
import com.lifetrace.ai.data.local.entity.TravelSessionEntity
import com.lifetrace.ai.data.local.entity.VisitedPlaceEntity
import com.lifetrace.ai.detection.FrequentPlaceIdentifier
import com.lifetrace.ai.detection.MovementType
import com.lifetrace.ai.detection.PlaceRef
import com.lifetrace.ai.detection.StayDurationCalculator
import com.lifetrace.ai.domain.model.GpsPoint
import com.lifetrace.ai.security.DeviceCredentialStore
import com.lifetrace.ai.tracking.EventKind
import com.lifetrace.ai.tracking.FixQuality
import com.lifetrace.ai.tracking.PolylineEncoder
import com.lifetrace.ai.tracking.RawFix
import com.lifetrace.ai.tracking.RecordIds
import com.lifetrace.ai.tracking.SessionEvent
import com.lifetrace.ai.tracking.TrackingEngine
import com.lifetrace.ai.tracking.VisitEvent
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.TimeZone
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

sealed class RecordResult {
    data class Stored(val quality: FixQuality, val movement: MovementType) : RecordResult()
    /** Valid fix folded into an open visit without writing another identical row. */
    data class Coalesced(val movement: MovementType) : RecordResult()
    object Duplicate : RecordResult()
    object Rejected : RecordResult()
}

/**
 * The offline pipeline: RawFix -> (dedupe) -> TrackingEngine -> Room, all in ONE transaction.
 * Never touches the network; a failing/absent backend cannot affect recording.
 */
@Singleton
class TrackingRepository @Inject constructor(
    private val db: LifeTraceDatabase,
    private val gpsDao: GpsRecordDao,
    private val placeDao: VisitedPlaceDao,
    private val visitDao: PlaceVisitDao,
    private val sessionDao: TravelSessionDao,
    private val routeDao: RouteDao,
    private val credentialStore: DeviceCredentialStore
) {
    private val mutex = Mutex()
    private var engine: TrackingEngine? = null

    /** Build/restore the engine from the database (call when tracking starts). */
    suspend fun prepare() = mutex.withLock { ensureEngine() }

    suspend fun recordLocation(fix: RawFix, now: Long = System.currentTimeMillis()): RecordResult =
        mutex.withLock {
            val deviceId = credentialStore.getOrCreateDeviceId()
            val eng = ensureEngine()
            val recordId = RecordIds.forFix(deviceId, fix)
            try {
                db.withTransaction {
                    if (gpsDao.exists(recordId)) return@withTransaction RecordResult.Duplicate
                    val out = eng.onFix(
                        GpsPoint(recordId, fix.latitude, fix.longitude, fix.timeMs, fix.accuracy, fix.speed, fix.bearing)
                    )
                    if (out.quality == FixQuality.INVALID) return@withTransaction RecordResult.Rejected

                    if (out.store) {
                        gpsDao.insert(
                            GpsRecordEntity(
                                recordId = recordId,
                                latitude = fix.latitude,
                                longitude = fix.longitude,
                                accuracy = fix.accuracy,
                                speed = fix.speed,
                                altitude = fix.altitude,
                                bearing = fix.bearing,
                                batteryPercent = fix.batteryPercent,
                                provider = fix.provider,
                                gpsTimestamp = fix.timeMs,
                                createdAt = now,
                                synced = false,
                                deviceId = deviceId,
                                qualityFlag = out.quality.name,
                                movementType = out.movement.name,
                                sessionId = out.activeSessionId,
                                visitId = out.activeVisitId,
                                tzOffsetMinutes = TimeZone.getDefault().getOffset(fix.timeMs) / 60_000
                            )
                        )
                    }
                    if (out.promotedRecordIds.isNotEmpty()) gpsDao.setQuality(out.promotedRecordIds, FixQuality.GOOD.name)
                    out.visitEvents.forEach { applyVisit(it, deviceId, now) }
                    out.sessionEvents.forEach { applySession(it, now) }

                    if (out.store) RecordResult.Stored(out.quality, out.movement)
                    else RecordResult.Coalesced(out.movement)
                }
            } catch (e: Throwable) {
                // The engine may have advanced past what was committed: rebuild from the DB next time.
                engine = null
                throw e
            }
        }

    /** User stopped tracking: close the open visit/session using only data already seen. */
    suspend fun closeOpenOnStop(now: Long = System.currentTimeMillis()) = mutex.withLock {
        val eng = engine ?: return@withLock
        val deviceId = credentialStore.getOrCreateDeviceId()
        try {
            db.withTransaction {
                val (ve, se) = eng.closeOpen()
                ve.forEach { applyVisit(it, deviceId, now) }
                se.forEach { applySession(it, now) }
            }
        } finally {
            engine = null
        }
    }

    // ------------------------------------------------------------------

    private suspend fun ensureEngine(): TrackingEngine {
        engine?.let { return it }
        val deviceId = credentialStore.getOrCreateDeviceId()
        val eng = TrackingEngine(deviceId)
        val openVisit = visitDao.getOpenVisit()
        val openSession = sessionDao.getOpenSession()
        val boundary = maxOf(visitDao.lastClosedDeparture() ?: 0L, sessionDao.lastClosedEnd() ?: 0L)
        val recent = gpsDao.getRecentGoodAfter(boundary, 60).reversed().map {
            GpsPoint(it.recordId, it.latitude, it.longitude, it.gpsTimestamp, it.accuracy, it.speed, it.bearing)
        }
        eng.restore(
            recent,
            openVisit?.let {
                com.lifetrace.ai.tracking.VisitSnapshot(
                    it.visitId, it.latitude, it.longitude, it.arrivalTime, it.lastSeenTime, null,
                    it.pointCount, it.meanAccuracy, false
                )
            },
            openSession?.let {
                com.lifetrace.ai.tracking.SessionSnapshot(
                    it.sessionId, it.startLatitude ?: 0.0, it.startLongitude ?: 0.0, it.startTime,
                    it.endLatitude ?: it.startLatitude ?: 0.0, it.endLongitude ?: it.startLongitude ?: 0.0,
                    it.endTime ?: it.startTime, it.distanceMeters ?: 0.0, it.pointCount,
                    it.movementType ?: "unknown", false
                )
            }
        )
        engine = eng
        return eng
    }

    private suspend fun applyVisit(ev: VisitEvent, deviceId: String, now: Long) {
        val s = ev.visit
        val existing = visitDao.getByVisitId(s.visitId)
        val placeId = existing?.placeId ?: findOrCreatePlace(s.latitude, s.longitude, s.arrivalMs, deviceId, now).placeId
        val durationSec = StayDurationCalculator.durationSeconds(s.arrivalMs, s.departureMs ?: s.lastSeenMs)
        val row = PlaceVisitEntity(
            id = existing?.id ?: 0,
            visitId = s.visitId,
            placeId = placeId,
            latitude = s.latitude,
            longitude = s.longitude,
            arrivalTime = s.arrivalMs,
            lastSeenTime = s.lastSeenMs,
            departureTime = s.departureMs,
            durationSeconds = durationSec,
            meanAccuracy = s.meanAccuracy,
            pointCount = s.pointCount,
            isComplete = s.closed,
            synced = false,                      // any change makes it pending again
            syncFailCount = 0,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now
        )
        if (existing == null) visitDao.insert(row) else visitDao.update(row)

        if (ev.kind == EventKind.OPENED || ev.kind == EventKind.CLOSED) {
            gpsDao.assignVisit(s.visitId, s.arrivalMs, s.departureMs ?: s.lastSeenMs)
        }
        if (ev.kind == EventKind.CLOSED && (existing == null || !existing.isComplete)) {
            val place = placeDao.getByPlaceId(placeId)
            if (place != null) {
                placeDao.update(
                    place.copy(
                        visitCount = place.visitCount + 1,
                        totalDurationSeconds = place.totalDurationSeconds + durationSec,
                        firstVisitAt = place.firstVisitAt ?: s.arrivalMs,
                        lastVisitAt = s.departureMs ?: s.lastSeenMs,
                        synced = false,
                        syncFailCount = 0,
                        updatedAt = now
                    )
                )
            }
        }
    }

    private suspend fun findOrCreatePlace(
        lat: Double, lon: Double, arrivalMs: Long, deviceId: String, now: Long
    ): VisitedPlaceEntity {
        val all = placeDao.getAll()
        val match = FrequentPlaceIdentifier.findMatch(all.map { PlaceRef(it.placeId, it.latitude, it.longitude) }, lat, lon)
        if (match != null) return all.first { it.placeId == match.placeId }
        val place = VisitedPlaceEntity(
            placeId = UUID.nameUUIDFromBytes("$deviceId|place|$arrivalMs".toByteArray()).toString(),
            name = FrequentPlaceIdentifier.defaultName(all.size),
            latitude = lat,
            longitude = lon,
            createdAt = now,
            updatedAt = now
        )
        placeDao.insert(place)
        return place
    }

    private suspend fun applySession(ev: SessionEvent, now: Long) {
        val s = ev.session
        val existing = sessionDao.getBySessionId(s.sessionId)
        val row = TravelSessionEntity(
            id = existing?.id ?: 0,
            sessionId = s.sessionId,
            startLatitude = s.startLatitude,
            startLongitude = s.startLongitude,
            endLatitude = s.endLatitude,
            endLongitude = s.endLongitude,
            startTime = s.startMs,
            endTime = s.endMs,
            durationSeconds = (s.endMs - s.startMs).coerceAtLeast(0) / 1000,
            distanceMeters = s.distanceMeters,
            movementType = s.movementType,
            pointCount = s.pointCount,
            isComplete = s.closed,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now,
            synced = false,
            syncFailCount = 0
        )
        if (existing == null) sessionDao.insert(row) else sessionDao.update(row)

        when (ev.kind) {
            EventKind.OPENED -> gpsDao.assignSession(s.sessionId, s.startMs, s.endMs)
            EventKind.CLOSED -> {
                gpsDao.assignSession(s.sessionId, s.startMs, s.endMs)
                gpsDao.trimSession(s.sessionId, s.endMs)
                val pts = gpsDao.routePoints(s.sessionId, s.endMs)
                routeDao.deleteBySessionId(s.sessionId)
                routeDao.insert(
                    RouteEntity(
                        sessionId = s.sessionId,
                        encodedPolyline = if (pts.isEmpty()) null else PolylineEncoder.encode(pts.map { it.latitude to it.longitude }),
                        pointCount = pts.size,
                        createdAt = now
                    )
                )
            }
            EventKind.UPDATED -> Unit
        }
    }
}
