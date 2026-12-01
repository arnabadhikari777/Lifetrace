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

    @Query("SELECT * FROM routes WHERE sessionId = :sessionId LIMIT 1")
    suspend fun getBySessionId(sessionId: String): RouteEntity?
}
