package com.lifetrace.ai.data.repository

import com.lifetrace.ai.data.local.dao.GpsRecordDao
import com.lifetrace.ai.data.local.entity.GpsRecordEntity
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LocationRepository @Inject constructor(
    private val gpsRecordDao: GpsRecordDao
) {
    suspend fun insert(record: GpsRecordEntity) = gpsRecordDao.insert(record)
    suspend fun getLatest() = gpsRecordDao.getLatest()
    suspend fun getBetween(start: Long, end: Long) = gpsRecordDao.getBetween(start, end)
    suspend fun count() = gpsRecordDao.count()
    suspend fun countUnsynced() = gpsRecordDao.countUnsynced()
    fun observeRecent(limit: Int = 100): Flow<List<GpsRecordEntity>> = gpsRecordDao.observeRecent(limit)
    suspend fun getUnsynced(limit: Int = 200) =
        gpsRecordDao.getUnsynced(limit, com.lifetrace.ai.core.constants.AppConstants.SYNC_MAX_FAIL_COUNT)
    suspend fun markSynced(ids: List<String>) = gpsRecordDao.markSynced(ids)
}
