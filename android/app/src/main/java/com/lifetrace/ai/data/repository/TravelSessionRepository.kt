package com.lifetrace.ai.data.repository

import com.lifetrace.ai.data.local.dao.TravelSessionDao
import com.lifetrace.ai.data.local.entity.TravelSessionEntity
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TravelSessionRepository @Inject constructor(
    private val dao: TravelSessionDao
) {
    fun observeRecent(limit: Int = 50): Flow<List<TravelSessionEntity>> = dao.observeRecent(limit)
    suspend fun getBetween(start: Long, end: Long) = dao.getBetween(start, end)
    suspend fun getOpenSession() = dao.getOpenSession()
    suspend fun upsert(session: TravelSessionEntity) = dao.insert(session)
    suspend fun update(session: TravelSessionEntity) = dao.update(session)
    suspend fun count() = dao.count()
}
