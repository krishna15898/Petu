package com.example.petu.core.ai.catalog

import com.example.petu.core.ai.provider.ProviderId

object ModelCatalog {

    val models: List<ModelInfo> = listOf(
        ModelInfo("gemini-3.8-flash", ProviderId.GEMINI, "Gemini 3.8 Flash · latest", supportsVision = true),
        ModelInfo("gemini-3.1-pro-preview", ProviderId.GEMINI, "Gemini 3.1 Pro", supportsVision = true),
        ModelInfo("gemini-3.5-flash", ProviderId.GEMINI, "Gemini 3.5 Flash · balanced", supportsVision = true),
        ModelInfo("gemini-3.5-flash-lite", ProviderId.GEMINI, "Gemini 3.5 Flash-Lite", supportsVision = true),
        ModelInfo("gemini-2.5-flash", ProviderId.GEMINI, "Gemini 2.5 Flash · legacy", supportsVision = true),
        ModelInfo("gpt-6-astra", ProviderId.OPENAI, "GPT-6 Astra", supportsVision = true),
        ModelInfo("gpt-6-sol", ProviderId.OPENAI, "GPT-6 Sol · balanced", supportsVision = true),
        ModelInfo("gpt-6-luna", ProviderId.OPENAI, "GPT-6 Luna", supportsVision = true),
        ModelInfo("gpt-5", ProviderId.OPENAI, "GPT-5 · legacy", supportsVision = true),
        ModelInfo("claude-fable-5-1", ProviderId.ANTHROPIC, "Claude Fable 5.1", supportsVision = true),
        ModelInfo("claude-opus-5-5", ProviderId.ANTHROPIC, "Claude Opus 5.5 · deep reasoning", supportsVision = true),
        ModelInfo("claude-sonnet-5-5", ProviderId.ANTHROPIC, "Claude Sonnet 5.5 · balanced", supportsVision = true),
        ModelInfo("claude-haiku-4-5", ProviderId.ANTHROPIC, "Claude Haiku 4.5", supportsVision = true),
        // ADR-004's original picks (Gemma 3 1B/Gemma 2 2B) are gated on Hugging Face
        // (login + license acceptance), including the Gemma 3 270M variant checked
        // during that investigation. Newer Gemma families need their own artifact,
        // license and runtime verification before adding an anonymous download.
        // Every entry below is confirmed ungated the same way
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
            displayName = "Qwen3 0.6B Direct",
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
            id = "local-smollm2-360m",
            provider = ProviderId.LOCAL,
            displayName = "SmolLM2 360M · compact",
            supportsVision = false,
            local = LocalModelSpec(
                downloadUrl = "https://huggingface.co/litert-community/SmolLM2-360M-Instruct/resolve/" +
                    "507c99cfe6541ba2bcd84818786f7b025935e5e1/" +
                    "SmolLM2_360M_instruct.litertlm",
                sizeMb = 374,
                sha256 = "8e2834da211b439751af968ed650febdde5a8cb8d88bc6c1a3059f049caa5c2e",
            ),
        ),
        ModelInfo(
            id = "local-gemma4-e2b",
            provider = ProviderId.LOCAL,
            displayName = "Gemma 4 E2B · Google",
            supportsVision = true,
            local = LocalModelSpec(
                downloadUrl = "https://huggingface.co/litert-community/gemma-4-E2B-it-litert-lm/resolve/" +
                    "b3ca0d2f076785a8f4b2219ddbd2bdb99954eae1/" +
                    "gemma-4-E2B-it.litertlm",
                sizeMb = 2589,
                sha256 = "181938105e0eefd105961417e8da75903eacda102c4fce9ce90f50b97139a63c",
            ),
        ),
        ModelInfo(
            id = "local-phi4-mini",
            provider = ProviderId.LOCAL,
            displayName = "Phi-4 Mini · Microsoft · high RAM",
            supportsVision = false,
            local = LocalModelSpec(
                downloadUrl = "https://huggingface.co/litert-community/Phi-4-mini-instruct/resolve/" +
                    "8cd368be75fdb94d5a6f6f5b40f1ab22a6c2543e/" +
                    "Phi-4-mini-instruct_multi-prefill-seq_q8_ekv4096.litertlm",
                sizeMb = 3911,
                sha256 = "7764d4deb53800578307be33039476b38a6c370fff71bedb3c0552563e23ab02",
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
            displayName = "SmolLM3 3B",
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

    /** Keep retired variants resolvable for saved choices/jobs without offering more downloads. */
    val previousLocalModelIds: Set<String> = setOf("local-qwen3-0.6b", "local-qwen3.5-0.8b")
    val offeredModels: List<ModelInfo> = models.filterNot { it.id in previousLocalModelIds }
        .sortedWith(compareBy<ModelInfo> { it.provider == ProviderId.LOCAL }
            .thenBy { if (it.provider == ProviderId.LOCAL) it.supportsVision else false }
            .thenBy { if (it.provider == ProviderId.LOCAL) it.displayName.lowercase() else "" })

    fun find(id: String): ModelInfo? = models.find { it.id == id } ?: chatGptModel(id)

    /** Namespaced IDs keep account models distinct from billed API-key models,
     * including in restored preferences and pinned background jobs. */
    fun chatGptModel(id: String, displayName: String? = null): ModelInfo? {
        if (!id.startsWith(CHATGPT_PREFIX)) return null
        val slug = id.removePrefix(CHATGPT_PREFIX)
        if (slug.isBlank() || slug.length > 200 || slug.any { it.isISOControl() }) return null
        val knownModel = models.find { it.provider == ProviderId.OPENAI && it.id == slug }
        return ModelInfo(id, ProviderId.CHATGPT, displayName ?: "ChatGPT · $slug", knownModel?.supportsVision == true)
    }

    const val CHATGPT_PREFIX = "chatgpt/"
}
