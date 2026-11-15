package com.mrperfectlyfine.petu.core.ai.provider.openaicompat

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

@Serializable
data class ChatCompletionRequest(
    @SerialName("max_tokens") val maxTokens: Int,
    val model: String,
    val messages: List<ChatMessage>,
    @SerialName("response_format") val responseFormat: ChatResponseFormat? = null,
)

@Serializable
data class ChatMessage(val role: String, val content: List<ChatContentPart>)

@Serializable
sealed interface ChatContentPart

@Serializable
@SerialName("text")
data class ChatTextPart(val text: String) : ChatContentPart

@Serializable
@SerialName("image_url")
data class ChatImagePart(@SerialName("image_url") val imageUrl: ChatImageUrl) : ChatContentPart

@Serializable
data class ChatImageUrl(val url: String)

@Serializable
data class ChatResponseFormat(
    val type: String = "json_schema",
    @SerialName("json_schema") val jsonSchema: ChatJsonSchema,
)

@Serializable
data class ChatJsonSchema(val name: String = "response", val schema: JsonObject, val strict: Boolean = false)

@Serializable
data class ChatCompletionResponse(
    val choices: List<ChatChoice>? = null,
    val error: ChatError? = null,
)

@Serializable
data class ChatChoice(
    val message: ChatResponseMessage? = null,
    @SerialName("finish_reason") val finishReason: String? = null,
)

@Serializable
data class ChatResponseMessage(val content: String? = null, val refusal: String? = null)

@Serializable
data class ChatError(val message: String? = null)
