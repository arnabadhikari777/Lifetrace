package com.lifetrace.ai.data.repository

import com.lifetrace.ai.data.local.dao.VisitedPlaceDao
import com.lifetrace.ai.data.local.entity.VisitedPlaceEntity
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PlaceRepository @Inject constructor(
    private val dao: VisitedPlaceDao
) {
    fun observeAll(): Flow<List<VisitedPlaceEntity>> = dao.observeAll()
    suspend fun getAll() = dao.getAll()
    suspend fun upsert(place: VisitedPlaceEntity) = dao.insert(place)
    suspend fun getByPlaceId(id: String) = dao.getByPlaceId(id)
    suspend fun count() = dao.count()
}
