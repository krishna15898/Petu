package com.example.nutritrack.data.remote.dto

import com.example.nutritrack.core.model.NutrientDetail
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// --- REQUEST ---

@Serializable
data class GeminiRequest(
    val contents: List<Content>
)

@Serializable
data class Content(
    val parts: List<Part>
)

@Serializable
data class Part(
    val text: String? = null,
    @SerialName("inline_data")
    val inlineData: InlineData? = null
)

@Serializable
data class InlineData(
    @SerialName("mime_type")
    val mimeType: String,
    val data: String // Base64-encoded image
)

// --- RESPONSE ---

@Serializable
data class GeminiResponse(
    val candidates: List<Candidate>? = null,
    val promptFeedback: PromptFeedback? = null,
)

// New, resilient version
@Serializable
data class Candidate(
    val content: Content,
    val finishReason: String? = null, // Also good to make this nullable
    val index: Int? = null, // <-- Fix: Make nullable
    val safetyRatings: List<SafetyRating>? = null // <-- Fix: Make nullable
)

@Serializable
data class SafetyRating(
    val category: String,
    val probability: String
)

@Serializable
data class PromptFeedback(
    val safetyRatings: List<SafetyRating>
)