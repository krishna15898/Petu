package com.example.petu.data.remote.openai_dto

import kotlinx.serialization.Serializable

@Serializable
data class OpenAiResponse(
    val id: String? = null,
    val choices: List<Choice>? = null,
    val usage: Usage? = null,
    val error: Error? = null
)

@Serializable
data class Choice(
    val index: Int,
    val message: ResponseMessage,
)

@Serializable
data class ResponseMessage(
    val role: String,
    val content: String // The model's response is a string, which itself contains our desired JSON
)

@Serializable
data class Usage(
    val prompt_tokens: Int,
    val completion_tokens: Int,
    val total_tokens: Int
)

@Serializable
data class Error(
    val message: String,
    val type: String,
    val param: String?,
    val code: String?
)
