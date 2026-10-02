package com.example.petu.core.ai.catalog

import com.example.petu.core.ai.provider.ProviderId

object ModelCatalog {

    val models: List<ModelInfo> = listOf(
        ModelInfo("gemini-3.8-flash", ProviderId.GEMINI, "Gemini 3.8 Flash · latest", supportsVision = true),
        ModelInfo("gemini-3.1-pro-preview", ProviderId.GEMINI, "Gemini 3.1 Pro · highest quality", supportsVision = true),
        ModelInfo("gemini-3.5-flash", ProviderId.GEMINI, "Gemini 3.5 Flash · balanced", supportsVision = true),
        ModelInfo("gemini-3.5-flash-lite", ProviderId.GEMINI, "Gemini 3.5 Flash-Lite · fastest", supportsVision = true),
        ModelInfo("gemini-2.5-flash", ProviderId.GEMINI, "Gemini 2.5 Flash · legacy", supportsVision = true),
        ModelInfo("gpt-6-astra", ProviderId.OPENAI, "GPT-6 Astra · highest quality", supportsVision = true),
        ModelInfo("gpt-6-sol", ProviderId.OPENAI, "GPT-6 Sol · balanced", supportsVision = true),
        ModelInfo("gpt-6-luna", ProviderId.OPENAI, "GPT-6 Luna · fastest", supportsVision = true),
        ModelInfo("gpt-5", ProviderId.OPENAI, "GPT-5 · legacy", supportsVision = true),
        ModelInfo("claude-fable-5-1", ProviderId.ANTHROPIC, "Claude Fable 5.1 · highest quality", supportsVision = true),
        ModelInfo("claude-opus-5-5", ProviderId.ANTHROPIC, "Claude Opus 5.5 · deep reasoning", supportsVision = true),
        ModelInfo("claude-sonnet-5-5", ProviderId.ANTHROPIC, "Claude Sonnet 5.5 · balanced", supportsVision = true),
        ModelInfo("claude-haiku-4-5", ProviderId.ANTHROPIC, "Claude Haiku 4.5 · fastest", supportsVision = true),
        // ADR-004's original picks (Gemma 3 1B/Gemma 2 2B) are gated on Hugging Face
        // (login + license acceptance) - so is every other Gemma size checked since,
        // down to the 270M variant (litert-community's HF API reports
        // gated: "auto" for all of them) - so no anonymous downloadUrl works for a
        // public CI-built APK. Every entry below is confirmed ungated the same way
        // (HF API's `gated` field), with sha256/sizeMb checked against the upstream
        // file. Prefer immutable Hugging Face commit revisions over `resolve/main`:
        // LiteRT-community occasionally repacks bundle metadata under the same filename,
        // which changes the .litertlm SHA even when model weights are unchanged.
        // New local models: check both before adding - an ungated repo with no .litertlm
        // file (only .task/.tflite, the older MediaPipe format) doesn't work with this
        // project's LiteRT-LM runtime either (see Qwen2.5-0.5B-Instruct).
        ModelInfo(
            id = "local-qwen3-0.6b-direct",
            provider = ProviderId.LOCAL,
            displayName = "Qwen3 0.6B Direct · fastest",
            supportsVision = false,
            local = LocalModelSpec(
                downloadUrl = "https://huggingface.co/litert-community/Qwen3-0.6B-int4/resolve/" +
                    "6aa2daf8aba4aa456797fb8040b36a3948bcfda7/" +
                    "qwen3_0.6b_nothink_q4_block32_ekv1280.litertlm",
                sizeMb = 332,
                sha256 = "2df6821ec12702dafd33915e7a1a1adc7c4b053f3672fd9555dfaf3a114c4139",
            ),
        ),
        ModelInfo(
            id = "local-qwen3.5-0.8b",
            provider = ProviderId.LOCAL,
            displayName = "Qwen3.5 0.8B · newer",
            supportsVision = false,
            local = LocalModelSpec(
                downloadUrl = "https://huggingface.co/litert-community/Qwen3.5-0.8B/resolve/" +
                    "03d910d3643b5ef29babed32327bdfad39fd1aef/" +
                    "Qwen3.5-0.8B_int8.litertlm",
                sizeMb = 963,
                sha256 = "64ed396fcdae75e5158945c77a08142b1322ce1bbf1be4d2198783119a1169e8",
            ),
        ),
        ModelInfo(
            id = "local-qwen3-0.6b",
            provider = ProviderId.LOCAL,
            displayName = "Qwen3 0.6B Mixed INT4",
            supportsVision = false,
            local = LocalModelSpec(
                downloadUrl = "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/" +
                    "154c5de0fc0fc5002a7da570ba8c67edffa32ca2/" +
                    "qwen3_0_6b_mixed_int4.litertlm",
                sizeMb = 475,
                sha256 = "7900eb4e7362d88c58782c6f9999bb7a129e03544aa98b8f338ea0cc5d8c22c1",
            ),
        ),
        ModelInfo(
            id = "local-qwen2.5-1.5b",
            provider = ProviderId.LOCAL,
            displayName = "Qwen2.5 1.5B",
            supportsVision = false,
            local = LocalModelSpec(
                downloadUrl = "https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct/resolve/" +
                    "19edb84c69a0212f29a6ef17ba0d6f278b6a1614/" +
                    "Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm",
                sizeMb = 1524,
                sha256 = "faa60663b333290c1496c499828b21d3e3254a788cacd8cce917ce0f761a2dc9",
            ),
        ),
        ModelInfo(
            id = "local-lfm2.5-1.2b-thinking",
            provider = ProviderId.LOCAL,
            displayName = "LFM2.5 1.2B Thinking",
            supportsVision = false,
            local = LocalModelSpec(
                downloadUrl = "https://huggingface.co/litert-community/LFM2.5-1.2B-Thinking/resolve/" +
                    "1b1e49ad9dccdededc9d03bc0fe3071d83595d75/" +
                    "LFM2.5-1.2B-Thinking_int4.litertlm",
                sizeMb = 702,
                sha256 = "0dfe157d03f1b16c78595e4570e84a1c0bf224324cebd95d2245e1ede35e4766",
            ),
        ),
        ModelInfo(
            id = "local-smollm3-3b",
            provider = ProviderId.LOCAL,
            displayName = "SmolLM3 3B · highest quality",
            supportsVision = false,
            local = LocalModelSpec(
                downloadUrl = "https://huggingface.co/litert-community/SmolLM3-3B/resolve/" +
                    "c29e7655125fe754c483dfdf5e31a10acf0a51fb/" +
                    "SmolLM3-3B_q4_block32_ekv4096.litertlm",
                sizeMb = 1910,
                sha256 = "119fc1f266c445e9ffbc8c16695eb325b629da3fd464e73a75e5db14ef3926c3",
            ),
        ),
    )

    val default: ModelInfo = models.first { it.id == "gemini-3.8-flash" }

    fun find(id: String): ModelInfo? = models.find { it.id == id }
}
