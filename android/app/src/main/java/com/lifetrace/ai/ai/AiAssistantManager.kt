package com.lifetrace.ai.ai

import com.lifetrace.ai.data.repository.AiRepository
import com.lifetrace.ai.sync.ConnectivityMonitor
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AiAssistantManager @Inject constructor(
    private val aiRepository: AiRepository,
    private val connectivityMonitor: ConnectivityMonitor
) {
    suspend fun ask(question: String, dateHint: String? = null): String {
        if (!connectivityMonitor.isOnline()) {
            return "You are currently offline. Please connect to the internet to use AI Assistant."
        }
        return try {
            val resp = aiRepository.ask(question, dateHint)
            resp.answer
        } catch (e: Exception) {
            "Unable to reach AI service: ${e.message}"
        }
    }
}
