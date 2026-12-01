package com.lifetrace.ai.domain.usecase

import com.lifetrace.ai.ai.AiAssistantManager
import javax.inject.Inject

class AskAiAssistantUseCase @Inject constructor(
    private val manager: AiAssistantManager
) {
    suspend operator fun invoke(question: String, dateHint: String? = null): String =
        manager.ask(question, dateHint)
}
