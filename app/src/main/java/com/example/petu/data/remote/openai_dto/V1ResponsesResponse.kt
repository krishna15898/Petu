package com.example.petu.data.remote.openai_dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

// This file contains common data classes used by both CreateResponseDto and GetResponseDto

@Serializable
sealed interface OutputPart

@Serializable
@SerialName("message")
data class OutputMessage(
    val id: String? = null,
    val status: String? = null,
    val role: String? = null,
    val content: List<OutputContentPart>
) : OutputPart

@Serializable
@SerialName("reasoning")
data class ReasoningOutput(
    val id: String? = null,
    val summary: List<JsonElement>? = null
) : OutputPart

@Serializable
sealed interface OutputContentPart

@Serializable
@SerialName("output_text")
data class OutputText(
    val text: String,
    val annotations: List<JsonElement>? = null
) : OutputContentPart

@Serializable
data class Error(
    val code: String? = null,
    val message: String
)

@Serializable
data class IncompleteDetails(
    val reason: String? = null
)

@Serializable
data class TopLevelReasoning(
    val effort: JsonElement? = null,
    val summary: JsonElement? = null
)

@Serializable
data class Usage(
    @SerialName("input_tokens")
    val inputTokens: Int? = null,
    @SerialName("input_tokens_details")
    val inputTokensDetails: InputTokensDetails? = null,
    @SerialName("output_tokens")
    val outputTokens: Int? = null,
    @SerialName("output_tokens_details")
    val outputTokensDetails: OutputTokensDetails? = null,
    @SerialName("total_tokens")
    val totalTokens: Int? = null
)

@Serializable
data class InputTokensDetails(
    @SerialName("cached_tokens")
    val cachedTokens: Int? = null
)

@Serializable
data class OutputTokensDetails(
    @SerialName("reasoning_tokens")
    val reasoningTokens: Int? = null
)
