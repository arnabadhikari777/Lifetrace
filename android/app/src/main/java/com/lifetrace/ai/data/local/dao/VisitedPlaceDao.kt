package com.lifetrace.ai.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.lifetrace.ai.data.local.entity.VisitedPlaceEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface VisitedPlaceDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(place: VisitedPlaceEntity): Long

    @Update
    suspend fun update(place: VisitedPlaceEntity)

    @Query("SELECT * FROM visited_places ORDER BY visitCount DESC, lastVisitAt DESC")
    fun observeAll(): Flow<List<VisitedPlaceEntity>>

    @Query("SELECT * FROM visited_places ORDER BY visitCount DESC")
    suspend fun getAll(): List<VisitedPlaceEntity>

    @Query("SELECT * FROM visited_places WHERE placeId = :placeId LIMIT 1")
    suspend fun getByPlaceId(placeId: String): VisitedPlaceEntity?

    @Query("SELECT COUNT(*) FROM visited_places")
    suspend fun count(): Long

    @Query("SELECT * FROM visited_places WHERE synced = 0 AND syncFailCount < :maxFail ORDER BY id ASC LIMIT :limit")
    suspend fun getUnsynced(limit: Int, maxFail: Int): List<VisitedPlaceEntity>

    @Query("UPDATE visited_places SET synced = 1 WHERE placeId IN (:ids)")
    suspend fun markSynced(ids: List<String>)

    @Query("UPDATE visited_places SET syncFailCount = syncFailCount + 1 WHERE placeId IN (:ids)")
    suspend fun incrementFailCount(ids: List<String>)

    @Query("UPDATE visited_places SET syncFailCount = 0 WHERE synced = 0")
    suspend fun resetFailCounts()

    @Query("SELECT COUNT(*) FROM visited_places WHERE synced = 0")
    suspend fun countUnsynced(): Long

    /** Only flags as synced if the row was not modified after it was read for upload. */
    @Query("UPDATE visited_places SET synced = 1 WHERE placeId = :placeId AND updatedAt = :updatedAt")
    suspend fun markSyncedIfUnchanged(placeId: String, updatedAt: Long)
}
