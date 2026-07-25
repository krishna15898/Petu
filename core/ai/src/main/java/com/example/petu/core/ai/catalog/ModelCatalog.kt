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
        // ADR-004's original picks (Gemma 3 1B/Gemma 2 2B) are gated on Hugging Face
        // (login + license acceptance), so no anonymous downloadUrl works for a
        // public CI-built APK - this is the ungated substitute found instead.
        // sha256/sizeMb verified via an HTTP HEAD's x-linked-etag/x-linked-size.
        ModelInfo(
            id = "local-qwen2.5-1.5b",
            provider = ProviderId.LOCAL,
            displayName = "Qwen2.5 1.5B (offline)",
            supportsVision = false,
            local = LocalModelSpec(
                downloadUrl = "https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct/resolve/main/" +
                    "Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm",
                sizeMb = 1524,
                sha256 = "faa60663b333290c1496c499828b21d3e3254a788cacd8cce917ce0f761a2dc9",
            ),
        ),
    )

    val default: ModelInfo = models.first { it.id == "gemini-2.5-flash" }

    fun find(id: String): ModelInfo? = models.find { it.id == id }
}
