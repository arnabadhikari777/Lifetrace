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
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(session: TravelSessionEntity): Long

    @Update
    suspend fun update(session: TravelSessionEntity)

    @Query("SELECT * FROM travel_sessions ORDER BY startTime DESC LIMIT :limit")
    fun observeRecent(limit: Int = 50): Flow<List<TravelSessionEntity>>

    @Query("SELECT * FROM travel_sessions WHERE startTime BETWEEN :start AND :end ORDER BY startTime DESC")
    suspend fun getBetween(start: Long, end: Long): List<TravelSessionEntity>

    @Query("SELECT * FROM travel_sessions WHERE isComplete = 0 ORDER BY startTime DESC LIMIT 1")
    suspend fun getOpenSession(): TravelSessionEntity?

    @Query("SELECT COUNT(*) FROM travel_sessions")
    suspend fun count(): Long
}
