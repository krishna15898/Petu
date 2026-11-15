package com.mrperfectlyfine.petu.core.ai.provider

import com.mrperfectlyfine.petu.core.ai.catalog.ModelInfo
import kotlinx.serialization.json.JsonObject

data class LlmRequest(
    val model: ModelInfo,
    val system: String?,
    val parts: List<LlmPart>,
    /** Non-null requests structured JSON output matching this schema. */
    val jsonSchema: JsonObject? = null,
    val maxOutputTokens: Int = 4096,
)

data class TokenUsage(val inputTokens: Int?, val outputTokens: Int?)

data class LlmResponse(val text: String, val usage: TokenUsage?)
