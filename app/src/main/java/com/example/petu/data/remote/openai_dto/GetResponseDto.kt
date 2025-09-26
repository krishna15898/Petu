package com.example.petu.data.remote.openai_dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

// DTO for the GET /v1/responses/{response_id} endpoint
@Serializable
data class GetResponseDto(
    val id: String? = null,
    val `object`: String? = null,
    @SerialName("created_at")
    val createdAt: Long? = null,
    val status: String? = null,
    val model: String? = null,
    val error: Error? = null,
    val output: List<OutputPart>? = null,
    @SerialName("incomplete_details")
    val incompleteDetails: IncompleteDetails? = null,
    val instructions: String? = null,
    @SerialName("max_output_tokens")
    val maxOutputTokens: Int? = null,
    @SerialName("service_tier")
    val serviceTier: String? = null,
    @SerialName("parallel_tool_calls")
    val parallelToolCalls: Boolean? = null,
    @SerialName("previous_response_id")
    val previousResponseId: String? = null,
    val reasoning: TopLevelReasoning? = null,
    val store: Boolean? = null,
    val temperature: Double? = null,
    val text: JsonElement? = null,
    @SerialName("tool_choice")
    val toolChoice: String? = null,
    val tools: List<JsonElement>? = null,
    @SerialName("top_p")
    val topP: Double? = null,
    val truncation: String? = null,
    val usage: Usage? = null,
    val user: String? = null,
    val metadata: Map<String, String>? = null
)
