package com.example.petu.data.remote.openai_dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// DTO for the POST /v1/responses endpoint
@Serializable
data class CreateResponseDto(
    val id: String? = null,
    val `object`: String? = null,
    @SerialName("created_at")
    val createdAt: Long? = null,
    val status: String? = null,
    val model: String? = null,
    val error: Error? = null,
    val output: List<OutputPart>? = null,
    val usage: Usage? = null
)
