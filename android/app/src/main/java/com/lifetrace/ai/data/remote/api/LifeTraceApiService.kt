package com.lifetrace.ai.data.remote.api

import com.lifetrace.ai.data.remote.dto.AiChatRequest
import com.lifetrace.ai.data.remote.dto.AiChatResponse
import com.lifetrace.ai.data.remote.dto.DevicePairRequest
import com.lifetrace.ai.data.remote.dto.DevicePairResponse
import com.lifetrace.ai.data.remote.dto.GpsBatchRequest
import com.lifetrace.ai.data.remote.dto.GpsBatchResponse
import com.lifetrace.ai.data.remote.dto.LiveLocationRequest
import com.lifetrace.ai.data.remote.dto.SessionBatchRequest
import com.lifetrace.ai.data.remote.dto.PlaceBatchRequest
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST

interface LifeTraceApiService {
    @POST("devices/pair")
    suspend fun pairDevice(@Body body: DevicePairRequest): DevicePairResponse

    @POST("devices/heartbeat")
    suspend fun heartbeat(): Map<String, Any>

    @POST("location/live")
    suspend fun postLiveLocation(@Body body: LiveLocationRequest): Map<String, Any>

    @POST("sync/gps")
    suspend fun syncGps(@Body body: GpsBatchRequest): GpsBatchResponse

    @POST("sync/sessions")
    suspend fun syncSessions(@Body body: SessionBatchRequest): Map<String, Any>

    @POST("sync/places")
    suspend fun syncPlaces(@Body body: PlaceBatchRequest): Map<String, Any>

    @POST("ai/chat")
    suspend fun aiChat(@Body body: AiChatRequest): AiChatResponse
}
