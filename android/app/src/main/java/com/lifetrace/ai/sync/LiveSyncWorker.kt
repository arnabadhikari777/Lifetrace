package com.lifetrace.ai.sync

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.lifetrace.ai.data.local.dao.GpsRecordDao
import com.lifetrace.ai.data.remote.api.LifeTraceApiService
import com.lifetrace.ai.data.remote.dto.LiveLocationRequest
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

@HiltWorker
class LiveSyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val gpsRecordDao: GpsRecordDao,
    private val api: LifeTraceApiService
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        return try {
            val latest = gpsRecordDao.getLatest() ?: return Result.success()
            val fmt = DateTimeFormatter.ISO_INSTANT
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
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }
}
