package com.example.petu.data.remote.openai_dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class OpenAiRequest(
    val model: String,
    val messages: List<Message>,
    @SerialName("max_tokens")
    val maxTokens: Int
)

@Serializable
data class Message(
    val role: String,
    val content: List<ContentPart>
)

/**
 * A sealed interface for polymorphic serialization. The library will automatically add a
 * "type" field to the JSON based on the @SerialName of the actual subclass used.
 */
@Serializable
sealed interface ContentPart

@Serializable
@SerialName("text") // This tells the serializer to use "text" as the value for the 'type' discriminator
data class TextPart(
    val text: String
) : ContentPart

@Serializable
@SerialName("image_url") // This tells the serializer to use "image_url" as the value for the 'type' discriminator
data class ImageUrlPart(
    @SerialName("image_url") val imageUrl: ImageUrl
) : ContentPart

@Serializable
data class ImageUrl(
    val url: String
)
