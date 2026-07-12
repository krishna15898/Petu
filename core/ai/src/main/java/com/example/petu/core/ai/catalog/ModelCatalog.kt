package com.example.petu.core.ai.catalog

import com.example.petu.core.ai.provider.ProviderId

object ModelCatalog {

    val models: List<ModelInfo> = listOf(
        ModelInfo("gemini-2.5-flash", ProviderId.GEMINI, "Gemini 2.5 Flash", supportsVision = true),
        ModelInfo("gemini-2.5-pro", ProviderId.GEMINI, "Gemini 2.5 Pro", supportsVision = true),
        ModelInfo("gpt-4o", ProviderId.OPENAI, "GPT-4o", supportsVision = true),
        ModelInfo("gpt-5", ProviderId.OPENAI, "GPT-5", supportsVision = true),
        ModelInfo("claude-opus-4-8", ProviderId.ANTHROPIC, "Claude Opus 4.8", supportsVision = true),
        ModelInfo("claude-sonnet-5", ProviderId.ANTHROPIC, "Claude Sonnet 5", supportsVision = true),
        ModelInfo("claude-haiku-4-5", ProviderId.ANTHROPIC, "Claude Haiku 4.5", supportsVision = true),
        ModelInfo(
            id = "local-gemma3-1b",
            provider = ProviderId.LOCAL,
            displayName = "Gemma 3 1B",
            supportsVision = false,
            local = LocalModelSpec(downloadUrl = null, sizeMb = 500),
        ),
        ModelInfo(
            id = "local-gemma2-2b",
            provider = ProviderId.LOCAL,
            displayName = "Gemma 2 2B",
            supportsVision = false,
            local = LocalModelSpec(downloadUrl = null, sizeMb = 1300),
        ),
    )

    val default: ModelInfo = models.first { it.id == "gemini-2.5-flash" }

    fun find(id: String): ModelInfo? = models.find { it.id == id }
}
