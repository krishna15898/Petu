package com.example.petu.data.repository_impl

import android.graphics.Bitmap
import android.util.Log
import com.example.petu.BuildConfig
import com.example.petu.core.di.GeminiClient
import com.example.petu.core.util.toBase64
import com.example.petu.data.remote.dto.*
import com.example.petu.domain.repository.NutritionAnalyzer
import io.ktor.client.*
import io.ktor.client.call.*
import io.ktor.client.request.*
import io.ktor.http.*
import kotlinx.serialization.json.Json
import javax.inject.Inject

/**
 * An implementation of NutritionAnalyzer that uses the Google Gemini API.
 */
class GeminiAnalyzerImpl @Inject constructor(
    @GeminiClient private val httpClient: HttpClient
) : NutritionAnalyzer {

    private val jsonParser = Json { ignoreUnknownKeys = true }

    override suspend fun analyzeNutrition(imageBitmap: Bitmap, prompt: String, modelId: String): Result<ParsedNutritionResponse> {
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent?key=${BuildConfig.GEMINI_API_KEY}"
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
        return executeRequest(request, url)
    }

    override suspend fun analyzeNutritionFromText(description: String, prompt: String, modelId: String): Result<ParsedNutritionResponse> {
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$modelId:generateContent?key=${BuildConfig.GEMINI_API_KEY}"
        val fullPrompt = "$prompt\n\nFood Description: \"$description\""
        val request = GeminiRequest(
            contents = listOf(
                Content(
                    parts = listOf(Part(text = fullPrompt))
                )
            )
        )
        return executeRequest(request, url)
    }

    private suspend fun executeRequest(request: GeminiRequest, url: String): Result<ParsedNutritionResponse> {
        return try {
            Log.d("GeminiAnalyzerImpl", "Request: $request")
            Log.d("GeminiAnalyzerImpl", "URL: $url")
            val httpResponse = httpClient.post(url) {
                contentType(ContentType.Application.Json)
                setBody(request)
            }
            Log.d("GeminiAnalyzerImpl", "Raw HTTP Response: ${httpResponse.body<String>()}")

            val response: GeminiResponse = httpResponse.body()
            Log.d("GeminiAnalyzerImpl", "Response: $response")

            val responseText = response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
            if (responseText != null) {
                val cleanedJson = responseText.trim().removePrefix("```json").removeSuffix("```").trim()
                val parsedData = jsonParser.decodeFromString<ParsedNutritionResponse>(cleanedJson)
                Result.success(parsedData)
            } else {
                val errorReason = response.promptFeedback?.safetyRatings?.toString() ?: "No content in response"
                Result.failure(Exception("Analysis failed: $errorReason"))
            }
        } catch (e: Exception) {
            e.printStackTrace()
            Result.failure(e)
        }
    }
}
