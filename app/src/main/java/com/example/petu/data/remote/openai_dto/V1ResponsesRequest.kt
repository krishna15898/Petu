package com.example.petu.data.remote.openai_dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class V1ResponsesRequest(
    val model: String,
    val input: List<InputItem>,
    val instructions: String? = null,
    @SerialName("max_output_tokens")
    val maxOutputTokens: Int? = null,
    val background: Boolean? = null,
    val conversation: String? = null, // Can also be an object, simplified to String
    val include: List<String>? = null,
    @SerialName("max_tool_calls")
    val maxToolCalls: Int? = null,
    val metadata: Map<String, String>? = null,
    @SerialName("parallel_tool_calls")
    val parallelToolCalls: Boolean? = null,
    @SerialName("previous_response_id")
    val previousResponseId: String? = null,
    val prompt: Prompt? = null,
    @SerialName("prompt_cache_key")
    val promptCacheKey: String? = null,
    val reasoning: Reasoning? = null,
    @SerialName("safety_identifier")
    val safetyIdentifier: String? = null,
    @SerialName("service_tier")
    val serviceTier: String? = null,
    val store: Boolean? = null,
    val stream: Boolean? = null,
    @SerialName("stream_options")
    val streamOptions: StreamOptions? = null,
    val temperature: Double? = null,
    val text: TextConfig? = null,
    @SerialName("tool_choice")
    val toolChoice: String? = null, // Can also be an object, simplified to String
    val tools: List<Tool>? = null,
    @SerialName("top_logprobs")
    val topLogprobs: Int? = null,
    @SerialName("top_p")
    val topP: Double? = null,
    val truncation: String? = null,
    @Deprecated("Use safety_identifier and prompt_cache_key instead")
    val user: String? = null
)

@Serializable
data class InputItem(
    val role: String,
    val content: List<ContentPart>
)

@Serializable
sealed interface ContentPart

@Serializable
@SerialName("input_text")
data class InputText(
    val text: String
) : ContentPart

@Serializable
@SerialName("input_image")
data class InputImage(
    @SerialName("image_url")
    val imageUrl: String
) : ContentPart

// Placeholder data classes for complex objects
@Serializable
data class Prompt(val template: String, val variables: Map<String, String>)

@Serializable
data class Reasoning(val placeholder: String? = null) // Define properties as needed

@Serializable
data class StreamOptions(val placeholder: String? = null) // Define properties as needed

@Serializable
data class TextConfig(val placeholder: String? = null) // Define properties as needed

@Serializable
data class Tool(val type: String)
