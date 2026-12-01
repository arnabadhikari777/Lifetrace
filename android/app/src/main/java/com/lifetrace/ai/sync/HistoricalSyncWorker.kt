package com.lifetrace.ai.sync

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.lifetrace.ai.data.local.dao.GpsRecordDao
import com.lifetrace.ai.data.remote.api.LifeTraceApiService
import com.lifetrace.ai.data.remote.dto.GpsBatchRequest
import com.lifetrace.ai.data.remote.dto.GpsRecordDto
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/**
 * Uploads pending GPS records in batches.
 * Only marks records as synced when the server confirms insertion or reports them as already present.
 * Failed / rejected records remain pending for retry.
 */
@HiltWorker
class HistoricalSyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val gpsRecordDao: GpsRecordDao,
    private val api: LifeTraceApiService
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        return try {
            val pending = gpsRecordDao.getUnsynced(200)
            if (pending.isEmpty()) return Result.success()

            val fmt = DateTimeFormatter.ISO_INSTANT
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
                    gps_timestamp = fmt.format(
                        Instant.ofEpochMilli(it.gpsTimestamp).atOffset(ZoneOffset.UTC)
                    )
                )
            }

            val response = api.syncGps(GpsBatchRequest(dtos))

            // Backend returns inserted + skipped (duplicates). Both are safe to mark synced.
            // Errors list contains rejected record_ids — leave those pending.
            val errorIds = response.errors
                .mapNotNull { err ->
                    when (err) {
                        is Map<*, *> -> err["record_id"] as? String
                        else -> null
                    }
                }
                .toSet()

            val confirmedIds = pending
                .map { it.recordId }
                .filter { it !in errorIds }

            if (confirmedIds.isNotEmpty()) {
                gpsRecordDao.markSynced(confirmedIds)
            }

            // If everything failed, retry later
            if (confirmedIds.isEmpty() && pending.isNotEmpty()) {
                Result.retry()
            } else {
                Result.success()
            }
        } catch (e: Exception) {
            Result.retry()
        }
    }
}
