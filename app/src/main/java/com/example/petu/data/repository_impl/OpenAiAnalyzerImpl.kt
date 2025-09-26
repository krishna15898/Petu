package com.example.petu.data.repository_impl

import android.graphics.Bitmap
import android.util.Log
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

    private val openAiApiUrl = "https://api.openai.com/v1/responses"

    override suspend fun analyzeNutrition(imageBitmap: Bitmap, prompt: String, modelId: String): Result<ParsedNutritionResponse> {
        val base64Image = "data:image/jpeg;base64,${imageBitmap.toBase64()}"

        try {
            val request = V1ResponsesRequest(
                model = modelId,
                instructions = prompt,
                input = listOf(
                    InputItem(
                        role = "user",
                        content = listOf(
                            InputImage(imageUrl = base64Image)
                        )
                    )
                )
            )

            // 1. Create the response to get an ID, using CreateResponseDto
            val createResponse: CreateResponseDto = httpClient.post(openAiApiUrl) {
                setBody(request)
            }.body()

            val responseId = createResponse.id
            return if (responseId != null) {
                // 2. Retrieve the full response using the ID
                getResponse(responseId)
            } else {
                return Result.failure(Exception("Failed to get response ID from initial create call."))
            }

        } catch (e: Exception) {
            e.printStackTrace()
            return Result.failure(e)
        }
    }

    override suspend fun analyzeNutritionFromText(description: String, prompt: String, modelId: String): Result<ParsedNutritionResponse> {
        try {
            val request = V1ResponsesRequest(
                model = modelId,
                instructions = prompt,
                input = listOf(
                    InputItem(
                        role = "user",
                        content = listOf(
                            InputText(text = description)
                        )
                    )
                )
            )

            // 1. Create the response to get an ID, using CreateResponseDto
            val createResponse: CreateResponseDto = httpClient.post(openAiApiUrl) {
                setBody(request)
            }.body()

            val responseId = createResponse.id
            return if (responseId != null) {
                // 2. Retrieve the full response using the ID
                getResponse(responseId)
            } else {
                return Result.failure(Exception("Failed to get response ID from initial create call."))
            }

        } catch (e: Exception) {
            e.printStackTrace()
            return Result.failure(e)
        }
    }

    private suspend fun getResponse(responseId: String): Result<ParsedNutritionResponse> {
        try {
            Log.d("OpenAiAnalyzerImpl", "Retrieving response with ID: $responseId")
            // Retrieve the full response using GetResponseDto
            val getResponse: GetResponseDto = httpClient.get("$openAiApiUrl/$responseId").body()
            return parseOpenAiResponse(getResponse)
        } catch (e: Exception) {
            e.printStackTrace()
            return Result.failure(e)
        }
    }

    private fun parseOpenAiResponse(response: GetResponseDto): Result<ParsedNutritionResponse> {
        // First, check if the response object itself contains an error from the API
        if (response.error != null) {
            return Result.failure(Exception(response.error.message))
        }

        // Find the first 'message' in the output
        val outputMessage = response.output?.filterIsInstance<OutputMessage>()?.firstOrNull()
        val content = outputMessage?.content?.firstOrNull() as? OutputText

        if (content != null) {
            try {
                val jsonParser = Json { ignoreUnknownKeys = true }
                val cleanedJson = content.text.trim().removePrefix("```json").removeSuffix("```").trim()
                val parsedData = jsonParser.decodeFromString<ParsedNutritionResponse>(cleanedJson)
                return Result.success(parsedData)
            } catch (e: Exception) {
                return Result.failure(Exception("Failed to parse nested JSON from OpenAI response.", e))
            }
        } else {
            return Result.failure(Exception("Unknown OpenAI error: No valid content in response. Full response: $response"))
        }
    }
}
