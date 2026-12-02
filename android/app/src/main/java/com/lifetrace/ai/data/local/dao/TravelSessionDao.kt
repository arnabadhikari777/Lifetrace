package com.lifetrace.ai.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.lifetrace.ai.data.local.entity.TravelSessionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface TravelSessionDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(session: TravelSessionEntity): Long

    @Update
    suspend fun update(session: TravelSessionEntity)

    @Query("SELECT * FROM travel_sessions WHERE sessionId = :sessionId LIMIT 1")
    suspend fun getBySessionId(sessionId: String): TravelSessionEntity?

    @Query("SELECT * FROM travel_sessions ORDER BY startTime DESC LIMIT :limit")
    fun observeRecent(limit: Int = 50): Flow<List<TravelSessionEntity>>

    @Query("SELECT * FROM travel_sessions WHERE startTime <= :end AND COALESCE(endTime, startTime) >= :start ORDER BY startTime ASC")
    suspend fun getOverlapping(start: Long, end: Long): List<TravelSessionEntity>

    @Query("SELECT * FROM travel_sessions WHERE startTime BETWEEN :start AND :end ORDER BY startTime DESC")
    suspend fun getBetween(start: Long, end: Long): List<TravelSessionEntity>

    @Query("SELECT * FROM travel_sessions WHERE isComplete = 0 ORDER BY startTime DESC LIMIT 1")
    suspend fun getOpenSession(): TravelSessionEntity?

    @Query("SELECT MAX(endTime) FROM travel_sessions WHERE isComplete = 1")
    suspend fun lastClosedEnd(): Long?

    @Query("SELECT COUNT(*) FROM travel_sessions")
    suspend fun count(): Long

    @Query("SELECT * FROM travel_sessions WHERE synced = 0 AND syncFailCount < :maxFail ORDER BY startTime ASC LIMIT :limit")
    suspend fun getUnsynced(limit: Int, maxFail: Int): List<TravelSessionEntity>

    @Query("UPDATE travel_sessions SET synced = 1 WHERE sessionId IN (:ids)")
    suspend fun markSynced(ids: List<String>)

    @Query("UPDATE travel_sessions SET syncFailCount = syncFailCount + 1 WHERE sessionId IN (:ids)")
    suspend fun incrementFailCount(ids: List<String>)

    @Query("UPDATE travel_sessions SET syncFailCount = 0 WHERE synced = 0")
    suspend fun resetFailCounts()

    @Query("SELECT COUNT(*) FROM travel_sessions WHERE synced = 0")
    suspend fun countUnsynced(): Long

    @Query("SELECT * FROM travel_sessions WHERE id > :afterId ORDER BY id ASC LIMIT :limit")
    suspend fun getPageAfterId(afterId: Long, limit: Int): List<TravelSessionEntity>

    @Query("UPDATE travel_sessions SET synced = 1 WHERE sessionId = :sessionId AND updatedAt = :updatedAt")
    suspend fun markSyncedIfUnchanged(sessionId: String, updatedAt: Long)
}
