package com.example.nutritrack.data.repository_impl

import android.graphics.Bitmap
import com.example.nutritrack.BuildConfig
import com.example.nutritrack.core.util.toBase64
import com.example.nutritrack.data.remote.dto.*
import com.example.nutritrack.domain.repository.NutritionAnalyzer
import io.ktor.client.*
import io.ktor.client.call.*
import io.ktor.client.request.*
import io.ktor.client.statement.bodyAsText
import io.ktor.http.*
import kotlinx.serialization.json.Json
import javax.inject.Inject

class RemoteLlmAnalyzerImpl @Inject constructor(
    private val httpClient: HttpClient
) : NutritionAnalyzer {

    private val apiKey = BuildConfig.GEMINI_API_KEY
    private val url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-1.5-pro:generateContent?key=$apiKey"

    override suspend fun analyzeNutrition(imageBitmap: Bitmap, prompt: String): Result<ParsedNutritionResponse> {
        return try {
            val request = GeminiRequest(
                contents = listOf(
                    Content(
                        parts = listOf(
                            Part(text = prompt),
                            Part(inlineData = InlineData(mimeType = "image/jpeg", data = imageBitmap.toBase64()))
                        )
                    )
                )
            )

            // --- STEP 1: PARSE THE OUTER ENVELOPE ---
            val response: GeminiResponse = httpClient.post(url) {
                contentType(ContentType.Application.Json)
                setBody(request)
            }.body()

            println("krishna" + response)

            val responseText = response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
            if (responseText != null) {
                // --- STEP 2: PARSE THE INNER JSON STRING ---

                // THE FIX IS HERE: Clean the string before parsing
                val cleanedJson = responseText
                    .trim() // Remove leading/trailing whitespace
                    .removePrefix("```json") // Remove the starting fence
                    .removePrefix("```")     // Also handle cases without 'json'
                    .removeSuffix("```")     // Remove the ending fence
                    .trim() // Trim again to be safe

                try {
                    // Parse the CLEANED string
                    val parsedData = Json.decodeFromString<ParsedNutritionResponse>(cleanedJson)
                    Result.success(parsedData)
                } catch (e: Exception) {
                    // Catch parsing errors specifically
                    println("Failed to parse cleaned JSON: $cleanedJson")
                    Result.failure(Exception("Failed to parse model response.", e))
                }

            } else {
                val errorReason = response.promptFeedback?.safetyRatings?.toString() ?: "No content in response"
                Result.failure(Exception("Analysis failed: $errorReason"))
            }

        } catch (e: Exception) {
            // Log the specific Ktor exception to see the server's response
            if (e is io.ktor.client.plugins.ClientRequestException) {
                val errorResponse = e.response.bodyAsText()
                println("Gemini API Error Response: $errorResponse")
                return Result.failure(Exception("API Error: $errorResponse", e))
            }
            e.printStackTrace()
            Result.failure(e)
        }
    }
}