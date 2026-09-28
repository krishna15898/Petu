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
            displayName = "Qwen3 0.6B Direct (offline, fastest)",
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
            displayName = "Qwen3.5 0.8B (offline, newer)",
            supportsVision = false,
            local = LocalModelSpec(
                downloadUrl = "https://huggingface.co/litert-community/Qwen3.5-0.8B/resolve/main/" +
                    "Qwen3.5-0.8B_int8.litertlm",
                sizeMb = 963,
                sha256 = "684d4d34adf7176eb47f6026ff65c33d42584737254e5524a8d1ad62edc21b98",
            ),
        ),
        ModelInfo(
            id = "local-qwen3-0.6b",
            provider = ProviderId.LOCAL,
            displayName = "Qwen3 0.6B Mixed INT4 (offline)",
            supportsVision = false,
            local = LocalModelSpec(
                downloadUrl = "https://huggingface.co/litert-community/Qwen3-0.6B/resolve/main/" +
                    "qwen3_0_6b_mixed_int4.litertlm",
                sizeMb = 475,
                sha256 = "b1baab462f6be49d70eada79d715c2c52cd9ece0cad00bddf6a2c097d23498e9",
            ),
        ),
        ModelInfo(
            id = "local-qwen2.5-1.5b",
            provider = ProviderId.LOCAL,
            displayName = "Qwen2.5 1.5B (offline)",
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
            displayName = "LFM2.5 1.2B Thinking (offline)",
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
            displayName = "SmolLM3 3B (offline, highest quality)",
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

    val default: ModelInfo = models.first { it.id == "gemini-2.5-flash" }

    fun find(id: String): ModelInfo? = models.find { it.id == id }
}
