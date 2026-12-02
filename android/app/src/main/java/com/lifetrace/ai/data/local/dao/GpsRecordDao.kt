package com.lifetrace.ai.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.lifetrace.ai.data.local.entity.GpsRecordEntity
import kotlinx.coroutines.flow.Flow

data class LatLonRow(val latitude: Double, val longitude: Double)

@Dao
interface GpsRecordDao {
    /** IGNORE: a record with an existing recordId is silently skipped (returns -1). */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(record: GpsRecordEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(records: List<GpsRecordEntity>): List<Long>

    @Query("SELECT EXISTS(SELECT 1 FROM gps_records WHERE recordId = :recordId)")
    suspend fun exists(recordId: String): Boolean

    @Query("SELECT * FROM gps_records WHERE recordId = :recordId LIMIT 1")
    suspend fun getByRecordId(recordId: String): GpsRecordEntity?

    // ---- sync ----
    @Query(
        "SELECT * FROM gps_records WHERE synced = 0 AND syncFailCount < :maxFail " +
            "ORDER BY gpsTimestamp ASC LIMIT :limit"
    )
    suspend fun getUnsynced(limit: Int, maxFail: Int): List<GpsRecordEntity>

    @Query("UPDATE gps_records SET synced = 1 WHERE recordId IN (:ids)")
    suspend fun markSynced(ids: List<String>)

    @Query("UPDATE gps_records SET syncFailCount = syncFailCount + 1 WHERE recordId IN (:ids)")
    suspend fun incrementFailCount(ids: List<String>)

    @Query("UPDATE gps_records SET syncFailCount = 0 WHERE synced = 0")
    suspend fun resetFailCounts()

    @Query("SELECT COUNT(*) FROM gps_records WHERE synced = 0")
    suspend fun countUnsynced(): Long

    @Query("SELECT COUNT(*) FROM gps_records WHERE synced = 0 AND syncFailCount >= :maxFail")
    suspend fun countParked(maxFail: Int): Long

    @Query("SELECT COUNT(*) FROM gps_records WHERE synced = 0")
    fun observeUnsyncedCount(): Flow<Long>

    // ---- quality / association ----
    @Query("UPDATE gps_records SET qualityFlag = :flag WHERE recordId IN (:ids)")
    suspend fun setQuality(ids: List<String>, flag: String)

    @Query(
        "UPDATE gps_records SET visitId = :visitId WHERE visitId IS NULL AND qualityFlag = 'GOOD' " +
            "AND gpsTimestamp BETWEEN :fromMs AND :toMs"
    )
    suspend fun assignVisit(visitId: String, fromMs: Long, toMs: Long)

    @Query(
        "UPDATE gps_records SET sessionId = :sessionId WHERE sessionId IS NULL AND qualityFlag = 'GOOD' " +
            "AND gpsTimestamp BETWEEN :fromMs AND :toMs"
    )
    suspend fun assignSession(sessionId: String, fromMs: Long, toMs: Long)

    @Query("UPDATE gps_records SET sessionId = NULL WHERE sessionId = :sessionId AND gpsTimestamp > :afterMs")
    suspend fun trimSession(sessionId: String, afterMs: Long)

    @Query(
        "SELECT latitude, longitude FROM gps_records WHERE sessionId = :sessionId AND qualityFlag = 'GOOD' " +
            "AND gpsTimestamp <= :untilMs ORDER BY gpsTimestamp ASC"
    )
    suspend fun routePoints(sessionId: String, untilMs: Long): List<LatLonRow>

    // ---- queries ----
    @Query("SELECT * FROM gps_records WHERE gpsTimestamp BETWEEN :start AND :end ORDER BY gpsTimestamp ASC")
    suspend fun getBetween(start: Long, end: Long): List<GpsRecordEntity>

    @Query("SELECT COUNT(*) FROM gps_records WHERE gpsTimestamp BETWEEN :start AND :end")
    suspend fun countBetween(start: Long, end: Long): Long

    @Query("SELECT * FROM gps_records ORDER BY gpsTimestamp DESC LIMIT 1")
    suspend fun getLatest(): GpsRecordEntity?

    @Query("SELECT * FROM gps_records WHERE qualityFlag = 'GOOD' ORDER BY gpsTimestamp DESC LIMIT 1")
    suspend fun getLatestGood(): GpsRecordEntity?

    @Query("SELECT * FROM gps_records WHERE qualityFlag = 'GOOD' AND gpsTimestamp > :afterMs ORDER BY gpsTimestamp DESC LIMIT :limit")
    suspend fun getRecentGoodAfter(afterMs: Long, limit: Int): List<GpsRecordEntity>

    @Query("SELECT * FROM gps_records ORDER BY gpsTimestamp DESC LIMIT :limit")
    fun observeRecent(limit: Int = 100): Flow<List<GpsRecordEntity>>

    @Query("SELECT COUNT(*) FROM gps_records")
    suspend fun count(): Long

    @Query("SELECT COUNT(*) FROM gps_records")
    fun observeCount(): Flow<Long>

    /** Keyset pagination used by the exporter so huge histories never load into memory at once. */
    @Query("SELECT * FROM gps_records WHERE id > :afterId ORDER BY id ASC LIMIT :limit")
    suspend fun getPageAfterId(afterId: Long, limit: Int): List<GpsRecordEntity>
}
