package com.mrperfectlyfine.petu.core.ai.provider.anthropic

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
data class AnthropicRequest(
    val model: String,
    @SerialName("max_tokens") val maxTokens: Int,
    val system: String? = null,
    val messages: List<AnthropicMessage>,
    @SerialName("output_config") val outputConfig: AnthropicOutputConfig? = null,
)

@Serializable
data class AnthropicMessage(val role: String, val content: List<AnthropicContentBlock>)

@Serializable
sealed interface AnthropicContentBlock

@Serializable
@SerialName("text")
data class AnthropicTextBlock(val text: String) : AnthropicContentBlock

// Recognize these response-only blocks without retaining reasoning or signature data.
@Serializable
@SerialName("thinking")
data object AnthropicThinkingBlock : AnthropicContentBlock

@Serializable
@SerialName("redacted_thinking")
data object AnthropicRedactedThinkingBlock : AnthropicContentBlock

@Serializable
@SerialName("image")
data class AnthropicImageBlock(val source: AnthropicImageSource) : AnthropicContentBlock

@Serializable
data class AnthropicImageSource(
    val type: String = "base64",
    @SerialName("media_type") val mediaType: String = "image/jpeg",
    val data: String,
)

@Serializable
data class AnthropicOutputConfig(val format: AnthropicOutputFormat)

@Serializable
data class AnthropicOutputFormat(val type: String = "json_schema", val schema: JsonObject)

@Serializable
data class AnthropicResponse(
    val content: List<AnthropicContentBlock>? = null,
    val error: AnthropicError? = null,
    @SerialName("stop_reason") val stopReason: String? = null,
)

@Serializable
data class AnthropicError(val message: String? = null)
