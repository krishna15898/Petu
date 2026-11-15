package com.mrperfectlyfine.petu.core.ai.provider.openai

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
data class OpenAiCreateRequest(
    @SerialName("max_output_tokens") val maxOutputTokens: Int,
    val model: String,
    val instructions: String? = null,
    val input: List<OpenAiInputItem>,
    val text: OpenAiTextConfig? = null,
)

@Serializable
data class OpenAiInputItem(
    val role: String,
    val content: List<OpenAiContentPart>,
)

@Serializable
sealed interface OpenAiContentPart

@Serializable
@SerialName("input_text")
data class OpenAiInputText(val text: String) : OpenAiContentPart

@Serializable
@SerialName("input_image")
data class OpenAiInputImage(@SerialName("image_url") val imageUrl: String) : OpenAiContentPart

@Serializable
data class OpenAiTextConfig(val format: OpenAiResponseFormat)

@Serializable
data class OpenAiResponseFormat(
    val type: String = "json_schema",
    val name: String = "response",
    val schema: JsonObject,
    val strict: Boolean = false,
)

@Serializable
data class OpenAiCreateResponse(val id: String? = null, val error: OpenAiError? = null, val status: String? = null)

@Serializable
data class OpenAiGetResponse(
    val id: String? = null,
    val output: List<OpenAiOutputPart>? = null,
    val error: OpenAiError? = null,
    val status: String? = null,
)

@Serializable
data class OpenAiError(
    val message: String? = null,
    val type: String? = null,
    val code: String? = null,
)

@Serializable
sealed interface OpenAiOutputPart

@Serializable
@SerialName("message")
data class OpenAiOutputMessage(val content: List<OpenAiOutputContentPart> = emptyList()) : OpenAiOutputPart

@Serializable
@SerialName("reasoning")
data class OpenAiReasoningOutput(val id: String? = null) : OpenAiOutputPart

@Serializable
sealed interface OpenAiOutputContentPart

@Serializable
@SerialName("output_text")
data class OpenAiOutputText(val text: String) : OpenAiOutputContentPart

@Serializable
@SerialName("refusal")
data class OpenAiRefusal(val refusal: String) : OpenAiOutputContentPart
