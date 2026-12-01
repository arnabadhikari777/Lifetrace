package com.lifetrace.ai.domain.usecase

import com.lifetrace.ai.data.local.entity.GpsRecordEntity
import com.lifetrace.ai.data.repository.LocationRepository
import javax.inject.Inject

class GetTravelHistoryUseCase @Inject constructor(
    private val locationRepository: LocationRepository
) {
    suspend operator fun invoke(startMs: Long, endMs: Long): List<GpsRecordEntity> =
        locationRepository.getBetween(startMs, endMs)
}
