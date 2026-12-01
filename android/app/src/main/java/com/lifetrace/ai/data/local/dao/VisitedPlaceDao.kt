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
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(place: VisitedPlaceEntity): Long

    @Update
    suspend fun update(place: VisitedPlaceEntity)

    @Query("SELECT * FROM visited_places ORDER BY visitCount DESC")
    fun observeAll(): Flow<List<VisitedPlaceEntity>>

    @Query("SELECT * FROM visited_places ORDER BY visitCount DESC")
    suspend fun getAll(): List<VisitedPlaceEntity>

    @Query("SELECT * FROM visited_places WHERE placeId = :placeId LIMIT 1")
    suspend fun getByPlaceId(placeId: String): VisitedPlaceEntity?

    @Query("SELECT COUNT(*) FROM visited_places")
    suspend fun count(): Long
}
