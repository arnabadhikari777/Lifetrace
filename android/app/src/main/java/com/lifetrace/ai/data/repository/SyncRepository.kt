package com.lifetrace.ai.data.repository

import com.lifetrace.ai.data.local.dao.GpsRecordDao
import com.lifetrace.ai.data.remote.api.LifeTraceApiService
import com.lifetrace.ai.data.remote.dto.GpsBatchRequest
import com.lifetrace.ai.data.remote.dto.GpsRecordDto
import com.lifetrace.ai.data.remote.dto.LiveLocationRequest
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SyncRepository @Inject constructor(
    private val gpsRecordDao: GpsRecordDao,
    private val api: LifeTraceApiService
) {
    private val fmt = DateTimeFormatter.ISO_INSTANT

    suspend fun uploadPendingGps(limit: Int = 200): Int {
        val pending = gpsRecordDao.getUnsynced(limit)
        if (pending.isEmpty()) return 0
        val dtos = pending.map {
            GpsRecordDto(
                record_id = it.recordId,
                latitude = it.latitude,
                longitude = it.longitude,
                accuracy = it.accuracy,
                speed = it.speed,
                altitude = it.altitude,
                bearing = it.bearing,
                battery_percent = it.batteryPercent,
                provider = it.provider,
                gps_timestamp = fmt.format(Instant.ofEpochMilli(it.gpsTimestamp).atOffset(ZoneOffset.UTC))
            )
        }
        val response = api.syncGps(GpsBatchRequest(dtos))
        val errorIds = response.errors.mapNotNull {
            (it as? Map<*, *>)?.get("record_id") as? String
        }.toSet()
        val confirmed = pending.map { it.recordId }.filter { it !in errorIds }
        if (confirmed.isNotEmpty()) gpsRecordDao.markSynced(confirmed)
        return confirmed.size
    }

    suspend fun pushLiveLocation(): Boolean {
        val latest = gpsRecordDao.getLatest() ?: return false
        api.postLiveLocation(
            LiveLocationRequest(
                latitude = latest.latitude,
                longitude = latest.longitude,
                accuracy = latest.accuracy,
                speed = latest.speed,
                altitude = latest.altitude,
                battery_percent = latest.batteryPercent,
                gps_timestamp = fmt.format(Instant.ofEpochMilli(latest.gpsTimestamp).atOffset(ZoneOffset.UTC)),
                record_id = latest.recordId
            )
        )
        return true
    }
}
