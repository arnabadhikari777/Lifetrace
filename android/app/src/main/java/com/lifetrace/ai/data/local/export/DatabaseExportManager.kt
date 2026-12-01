package com.lifetrace.ai.data.local.export

import android.content.Context
import com.lifetrace.ai.data.local.dao.GpsRecordDao
import com.lifetrace.ai.data.local.dao.VisitedPlaceDao
import com.lifetrace.ai.data.local.dao.TravelSessionDao
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DatabaseExportManager @Inject constructor(
    private val gpsRecordDao: GpsRecordDao,
    private val visitedPlaceDao: VisitedPlaceDao,
    private val travelSessionDao: TravelSessionDao
) {
    suspend fun exportToJson(context: Context): File {
        val root = JSONObject()
        root.put("exported_at", Instant.now().toString())
        root.put("app", "LifeTrace AI")

        val gpsArr = JSONArray()
        gpsRecordDao.getAll().forEach { r ->
            gpsArr.put(JSONObject().apply {
                put("record_id", r.recordId)
                put("latitude", r.latitude)
                put("longitude", r.longitude)
                put("accuracy", r.accuracy)
                put("speed", r.speed)
                put("gps_timestamp", r.gpsTimestamp)
                put("battery_percent", r.batteryPercent)
            })
        }
        root.put("gps_records", gpsArr)

        val placesArr = JSONArray()
        visitedPlaceDao.getAll().forEach { p ->
            placesArr.put(JSONObject().apply {
                put("place_id", p.placeId)
                put("name", p.name)
                put("latitude", p.latitude)
                put("longitude", p.longitude)
                put("visit_count", p.visitCount)
            })
        }
        root.put("visited_places", placesArr)

        val dir = File(context.getExternalFilesDir(null), "exports").apply { mkdirs() }
        val file = File(dir, "lifetrace_export_${System.currentTimeMillis()}.json")
        file.writeText(root.toString(2))
        return file
    }
}
