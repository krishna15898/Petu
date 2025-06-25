package com.example.petu.data.repository_impl

import android.graphics.Bitmap
import com.example.petu.core.di.OpenAiClient
import com.example.petu.core.util.toBase64
import com.example.petu.data.remote.dto.ParsedNutritionResponse
import com.example.petu.data.remote.openai_dto.*
import com.example.petu.domain.repository.NutritionAnalyzer
import io.ktor.client.*
import io.ktor.client.call.*
import io.ktor.client.request.*
import kotlinx.serialization.json.Json
import javax.inject.Inject

class OpenAiAnalyzerImpl @Inject constructor(
    @OpenAiClient private val httpClient: HttpClient
) : NutritionAnalyzer {

    private val jsonParser = Json { ignoreUnknownKeys = true }
    private val openAiApiUrl = "https://api.openai.com/v1/chat/completions"

    override suspend fun analyzeNutrition(imageBitmap: Bitmap, prompt: String, modelId: String): Result<ParsedNutritionResponse> {
        val base64Image = "data:image/jpeg;base64,${imageBitmap.toBase64()}"

        try {
            val request = OpenAiRequest(
                model = modelId,
                messages = listOf(
                    Message(
                        role = "user",
                        content = listOf(
                            TextPart(text = prompt),
                            ImageUrlPart(imageUrl = ImageUrl(url = base64Image))
                        )
                    )
                ),
                maxTokens = 600
            )

            val response: OpenAiResponse = httpClient.post(openAiApiUrl) {
                setBody(request)
            }.body()

            return parseOpenAiResponse(response)

        } catch (e: Exception) {
            e.printStackTrace()
            return Result.failure(e)
        }
    }

    override suspend fun analyzeNutritionFromText(description: String, prompt: String, modelId: String): Result<ParsedNutritionResponse> {
        val fullPrompt = "$prompt\n\nFood Description: \"$description\""

        try {
            val request = OpenAiRequest(
                model = modelId,
                messages = listOf(
                    Message(
                        role = "user",
                        content = listOf(
                            TextPart(text = fullPrompt)
                        )
                    )
                ),
                maxTokens = 600
            )

            val response: OpenAiResponse = httpClient.post(openAiApiUrl) {
                setBody(request)
            }.body()

            return parseOpenAiResponse(response)

        } catch (e: Exception) {
            e.printStackTrace()
            return Result.failure(e)
        }
    }

    private fun parseOpenAiResponse(response: OpenAiResponse): Result<ParsedNutritionResponse> {
        val content = response.choices?.firstOrNull()?.message?.content
        if (content != null) {
            try {
                val cleanedJson = content.trim().removePrefix("```json").removeSuffix("```").trim()
                val parsedData = jsonParser.decodeFromString<ParsedNutritionResponse>(cleanedJson)
                return Result.success(parsedData)
            } catch (e: Exception) {
                return Result.failure(Exception("Failed to parse nested JSON from OpenAI response.", e))
            }
        } else {
            return Result.failure(Exception(response.error?.message ?: "Unknown OpenAI error: No content in response."))
        }
    }
}
