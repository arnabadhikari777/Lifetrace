package com.lifetrace.ai.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.lifetrace.ai.data.local.entity.GpsRecordEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface GpsRecordDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(record: GpsRecordEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(records: List<GpsRecordEntity>): List<Long>

    @Update
    suspend fun update(record: GpsRecordEntity)

    @Query("SELECT * FROM gps_records WHERE recordId = :recordId LIMIT 1")
    suspend fun getByRecordId(recordId: String): GpsRecordEntity?

    @Query("SELECT * FROM gps_records WHERE synced = 0 ORDER BY gpsTimestamp ASC LIMIT :limit")
    suspend fun getUnsynced(limit: Int = 200): List<GpsRecordEntity>

    @Query("UPDATE gps_records SET synced = 1 WHERE recordId IN (:ids)")
    suspend fun markSynced(ids: List<String>)

    @Query("SELECT * FROM gps_records WHERE gpsTimestamp BETWEEN :start AND :end ORDER BY gpsTimestamp ASC")
    suspend fun getBetween(start: Long, end: Long): List<GpsRecordEntity>

    @Query("SELECT * FROM gps_records ORDER BY gpsTimestamp DESC LIMIT 1")
    suspend fun getLatest(): GpsRecordEntity?

    @Query("SELECT * FROM gps_records ORDER BY gpsTimestamp DESC LIMIT :limit")
    fun observeRecent(limit: Int = 100): Flow<List<GpsRecordEntity>>

    @Query("SELECT COUNT(*) FROM gps_records")
    suspend fun count(): Long

    @Query("SELECT COUNT(*) FROM gps_records WHERE synced = 0")
    suspend fun countUnsynced(): Long

    @Query("SELECT * FROM gps_records ORDER BY gpsTimestamp ASC")
    suspend fun getAll(): List<GpsRecordEntity>
}
