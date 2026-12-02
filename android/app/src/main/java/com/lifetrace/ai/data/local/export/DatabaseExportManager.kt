package com.lifetrace.ai.data.local.export

import android.content.Context
import android.util.JsonWriter
import com.lifetrace.ai.core.util.TimeUtils
import com.lifetrace.ai.data.local.dao.GpsRecordDao
import com.lifetrace.ai.data.local.dao.PlaceVisitDao
import com.lifetrace.ai.data.local.dao.RouteDao
import com.lifetrace.ai.data.local.dao.TravelSessionDao
import com.lifetrace.ai.data.local.dao.VisitedPlaceDao
import com.lifetrace.ai.security.DeviceCredentialStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Full JSON export of everything stored on the phone (the primary record).
 * Streams to disk in pages, so very large histories never have to fit in memory.
 * Times are exported twice: epoch milliseconds (UTC, exact) and ISO-8601 UTC.
 */
@Singleton
class DatabaseExportManager @Inject constructor(
    private val gpsRecordDao: GpsRecordDao,
    private val visitedPlaceDao: VisitedPlaceDao,
    private val placeVisitDao: PlaceVisitDao,
    private val travelSessionDao: TravelSessionDao,
    private val routeDao: RouteDao,
    private val credentialStore: DeviceCredentialStore
) {
    suspend fun exportToJson(context: Context): File = withContext(Dispatchers.IO) {
        val dir = File(context.getExternalFilesDir(null), "exports").apply { mkdirs() }
        val file = File(dir, "lifetrace_export_${System.currentTimeMillis()}.json")
        val tmp = File(dir, file.name + ".tmp")
        tmp.bufferedWriter().use { out ->
            JsonWriter(out).use { w ->
                w.setIndent("  ")
                w.beginObject()
                w.name("format_version").value(2)
                w.name("app").value("LifeTrace AI")
                w.name("exported_at").value(Instant.now().toString())
                w.name("device_id").value(credentialStore.getOrCreateDeviceId())
                w.name("note").value("All timestamps are UTC. *_ms fields are epoch milliseconds; tz_offset_minutes is the phone's offset when the fix was recorded.")

                w.name("gps_records").beginArray()
                var after = 0L
                while (true) {
                    val page = gpsRecordDao.getPageAfterId(after, PAGE)
                    if (page.isEmpty()) break
                    for (r in page) {
                        w.beginObject()
                        w.name("record_id").value(r.recordId)
                        w.name("latitude").value(r.latitude)
                        w.name("longitude").value(r.longitude)
                        num(w, "accuracy", r.accuracy); num(w, "speed", r.speed)
                        num(w, "altitude", r.altitude); num(w, "bearing", r.bearing)
                        num(w, "battery_percent", r.batteryPercent)
                        str(w, "provider", r.provider)
                        w.name("gps_timestamp_ms").value(r.gpsTimestamp)
                        w.name("gps_timestamp").value(TimeUtils.epochMillisToIso(r.gpsTimestamp))
                        num(w, "tz_offset_minutes", r.tzOffsetMinutes)
                        w.name("quality").value(r.qualityFlag)
                        str(w, "movement_type", r.movementType)
                        str(w, "session_id", r.sessionId)
                        str(w, "visit_id", r.visitId)
                        w.name("synced").value(r.synced)
                        w.endObject()
                    }
                    after = page.last().id
                }
                w.endArray()

                w.name("visited_places").beginArray()
                for (p in visitedPlaceDao.getAll()) {
                    w.beginObject()
                    w.name("place_id").value(p.placeId)
                    w.name("name").value(p.name)
                    w.name("latitude").value(p.latitude)
                    w.name("longitude").value(p.longitude)
                    w.name("visit_count").value(p.visitCount)
                    w.name("total_duration_seconds").value(p.totalDurationSeconds)
                    num(w, "first_visit_at_ms", p.firstVisitAt); num(w, "last_visit_at_ms", p.lastVisitAt)
                    w.endObject()
                }
                w.endArray()

                w.name("place_visits").beginArray()
                after = 0L
                while (true) {
                    val page = placeVisitDao.getPageAfterId(after, PAGE)
                    if (page.isEmpty()) break
                    for (v in page) {
                        w.beginObject()
                        w.name("visit_id").value(v.visitId)
                        w.name("place_id").value(v.placeId)
                        w.name("latitude").value(v.latitude)
                        w.name("longitude").value(v.longitude)
                        w.name("arrival_ms").value(v.arrivalTime)
                        w.name("arrival").value(TimeUtils.epochMillisToIso(v.arrivalTime))
                        num(w, "departure_ms", v.departureTime)
                        str(w, "departure", v.departureTime?.let(TimeUtils::epochMillisToIso))
                        w.name("last_seen_ms").value(v.lastSeenTime)
                        w.name("duration_seconds").value(v.durationSeconds)
                        num(w, "mean_accuracy", v.meanAccuracy)
                        w.name("point_count").value(v.pointCount)
                        w.name("is_complete").value(v.isComplete)
                        w.endObject()
                    }
                    after = page.last().id
                }
                w.endArray()

                w.name("travel_sessions").beginArray()
                after = 0L
                while (true) {
                    val page = travelSessionDao.getPageAfterId(after, PAGE)
                    if (page.isEmpty()) break
                    for (s in page) {
                        w.beginObject()
                        w.name("session_id").value(s.sessionId)
                        num(w, "start_latitude", s.startLatitude); num(w, "start_longitude", s.startLongitude)
                        num(w, "end_latitude", s.endLatitude); num(w, "end_longitude", s.endLongitude)
                        w.name("start_ms").value(s.startTime)
                        w.name("start").value(TimeUtils.epochMillisToIso(s.startTime))
                        num(w, "end_ms", s.endTime)
                        str(w, "end", s.endTime?.let(TimeUtils::epochMillisToIso))
                        num(w, "duration_seconds", s.durationSeconds)
                        num(w, "distance_meters", s.distanceMeters)
                        str(w, "movement_type", s.movementType)
                        w.name("point_count").value(s.pointCount)
                        w.name("is_complete").value(s.isComplete)
                        w.endObject()
                    }
                    after = page.last().id
                }
                w.endArray()

                w.name("routes").beginArray()
                after = 0L
                while (true) {
                    val page = routeDao.getPageAfterId(after, PAGE)
                    if (page.isEmpty()) break
                    for (r in page) {
                        w.beginObject()
                        w.name("session_id").value(r.sessionId)
                        str(w, "encoded_polyline", r.encodedPolyline)
                        w.name("point_count").value(r.pointCount)
                        w.endObject()
                    }
                    after = page.last().id
                }
                w.endArray()
                w.endObject()
            }
        }
        // Only expose a file once it is complete.
        if (!tmp.renameTo(file)) { tmp.copyTo(file, overwrite = true); tmp.delete() }
        file
    }

    private fun num(w: JsonWriter, name: String, v: Number?) { w.name(name); if (v == null) w.nullValue() else w.value(v) }
    private fun str(w: JsonWriter, name: String, v: String?) { w.name(name); if (v == null) w.nullValue() else w.value(v) }

    private companion object { const val PAGE = 1000 }
}
