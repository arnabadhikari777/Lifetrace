package com.lifetrace.ai.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.lifetrace.ai.data.local.entity.PlaceVisitEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PlaceVisitDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(visit: PlaceVisitEntity): Long

    @Update
    suspend fun update(visit: PlaceVisitEntity)

    @Query("SELECT * FROM place_visits WHERE visitId = :visitId LIMIT 1")
    suspend fun getByVisitId(visitId: String): PlaceVisitEntity?

    @Query("SELECT * FROM place_visits WHERE isComplete = 0 ORDER BY arrivalTime DESC LIMIT 1")
    suspend fun getOpenVisit(): PlaceVisitEntity?

    @Query("SELECT MAX(departureTime) FROM place_visits WHERE isComplete = 1")
    suspend fun lastClosedDeparture(): Long?

    /** Visits that overlap [startMs, endMs] (still-open visits count as lasting until lastSeen). */
    @Query(
        "SELECT * FROM place_visits WHERE arrivalTime <= :endMs " +
            "AND COALESCE(departureTime, lastSeenTime) >= :startMs ORDER BY arrivalTime ASC"
    )
    suspend fun getOverlapping(startMs: Long, endMs: Long): List<PlaceVisitEntity>

    @Query("SELECT * FROM place_visits ORDER BY arrivalTime DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<PlaceVisitEntity>>

    @Query("SELECT * FROM place_visits WHERE synced = 0 AND syncFailCount < :maxFail ORDER BY arrivalTime ASC LIMIT :limit")
    suspend fun getUnsynced(limit: Int, maxFail: Int): List<PlaceVisitEntity>

    @Query("UPDATE place_visits SET synced = 1 WHERE visitId IN (:ids)")
    suspend fun markSynced(ids: List<String>)

    @Query("UPDATE place_visits SET syncFailCount = syncFailCount + 1 WHERE visitId IN (:ids)")
    suspend fun incrementFailCount(ids: List<String>)

    @Query("UPDATE place_visits SET syncFailCount = 0 WHERE synced = 0")
    suspend fun resetFailCounts()

    @Query("SELECT COUNT(*) FROM place_visits WHERE synced = 0")
    suspend fun countUnsynced(): Long

    @Query("SELECT * FROM place_visits WHERE id > :afterId ORDER BY id ASC LIMIT :limit")
    suspend fun getPageAfterId(afterId: Long, limit: Int): List<PlaceVisitEntity>

    @Query("SELECT COUNT(*) FROM place_visits")
    suspend fun count(): Long

    @Query("UPDATE place_visits SET synced = 1 WHERE visitId = :visitId AND updatedAt = :updatedAt")
    suspend fun markSyncedIfUnchanged(visitId: String, updatedAt: Long)
}
