package com.lifetrace.ai.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.lifetrace.ai.data.local.entity.RouteEntity

@Dao
interface RouteDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(route: RouteEntity): Long

    @Query("DELETE FROM routes WHERE sessionId = :sessionId")
    suspend fun deleteBySessionId(sessionId: String)

    @Query("SELECT * FROM routes WHERE sessionId = :sessionId LIMIT 1")
    suspend fun getBySessionId(sessionId: String): RouteEntity?

    @Query("SELECT * FROM routes WHERE id > :afterId ORDER BY id ASC LIMIT :limit")
    suspend fun getPageAfterId(afterId: Long, limit: Int): List<RouteEntity>
}
