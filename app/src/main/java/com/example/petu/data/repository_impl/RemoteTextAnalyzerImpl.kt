package com.example.petu.data.repository_impl

import com.example.petu.BuildConfig
import com.example.petu.data.remote.dto.Content
import com.example.petu.data.remote.dto.GeminiRequest
import com.example.petu.data.remote.dto.GeminiResponse
import com.example.petu.data.remote.dto.ParsedNutritionResponse
import com.example.petu.data.remote.dto.Part
import com.example.petu.domain.repository.TextNutritionAnalyzer
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.serialization.json.Json
import javax.inject.Inject

class RemoteTextAnalyzerImpl @Inject constructor(
    private val httpClient: HttpClient
) : TextNutritionAnalyzer {

    private val apiKey = BuildConfig.GEMINI_API_KEY
    // Note: The endpoint is the same, but the request body will be different.
    private val url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-1.5-pro:generateContent?key=$apiKey"

    override suspend fun analyzeNutritionFromText(description: String, prompt: String): Result<ParsedNutritionResponse> {
        return try {
            // Create a request with only text parts.
            val fullPrompt = "$prompt\n\nFood Description: \"$description\""
            val request = GeminiRequest(
                contents = listOf(
                    Content(
                        parts = listOf(Part(text = fullPrompt))
                    )
                )
            )

            val response: GeminiResponse = httpClient.post(url) {
                contentType(ContentType.Application.Json)
                setBody(request)
            }.body()

            val responseText = response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
            if (responseText != null) {
                // Clean the JSON string before parsing
                val cleanedJson = responseText
                    .trim()
                    .removePrefix("```json")
                    .removePrefix("```")
                    .removeSuffix("```")
                    .trim()

                try {
                    val parsedData = Json.decodeFromString<ParsedNutritionResponse>(cleanedJson)
                    Result.success(parsedData)
                } catch (e: Exception) {
                    println("Failed to parse cleaned JSON from text analysis: $cleanedJson")
                    Result.failure(Exception("Failed to parse model response.", e))
                }
            } else {
                val errorReason = response.promptFeedback?.safetyRatings?.toString() ?: "No content in response"
                Result.failure(Exception("Analysis failed: $errorReason"))
            }

        } catch (e: Exception) {
            if (e is ClientRequestException) {
                val errorResponse = e.response.bodyAsText()
                println("Gemini API Error Response (Text): $errorResponse")
                return Result.failure(Exception("API Error: $errorResponse", e))
            }
            e.printStackTrace()
            Result.failure(e)
        }
    }
}