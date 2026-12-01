package com.lifetrace.ai.data.repository

import com.lifetrace.ai.data.remote.api.LifeTraceApiService
import com.lifetrace.ai.data.remote.dto.AiChatRequest
import com.lifetrace.ai.data.remote.dto.AiChatResponse
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AiRepository @Inject constructor(
    private val api: LifeTraceApiService
) {
    suspend fun ask(question: String, dateHint: String? = null): AiChatResponse {
        return api.aiChat(AiChatRequest(question = question, date_hint = dateHint))
    }
}
