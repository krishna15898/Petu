package com.example.petu.core.ai.provider.gemini

import android.util.Base64
import com.example.petu.core.ai.di.AiHttpClient
import com.example.petu.core.ai.keys.ApiKeyStore
import com.example.petu.core.ai.provider.LlmPart
import com.example.petu.core.ai.provider.LlmProvider
import com.example.petu.core.ai.provider.LlmRequest
import com.example.petu.core.ai.provider.LlmResponse
import com.example.petu.core.ai.provider.ProviderId
import com.example.petu.core.common.AppError
import com.example.petu.core.common.AppResult
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import javax.inject.Inject

private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"

class GeminiProvider @Inject constructor(
    @AiHttpClient private val httpClient: HttpClient,
    private val apiKeyStore: ApiKeyStore,
) : LlmProvider {

    override val id: ProviderId = ProviderId.GEMINI

    override suspend fun generate(request: LlmRequest): AppResult<LlmResponse> {
        val apiKey = apiKeyStore.getKey(ProviderId.GEMINI)
            ?: return AppResult.Failure(AppError.Api(401, "No Gemini API key configured"))

        val body = GeminiRequest(
            contents = listOf(GeminiContent(parts = request.parts.map { it.toGeminiPart() })),
            systemInstruction = request.system?.let { GeminiContent(parts = listOf(GeminiPart(text = it))) },
            generationConfig = request.jsonSchema?.let {
                GeminiGenerationConfig(responseMimeType = "application/json", responseSchema = it)
            },
        )

        return try {
            val httpResponse = httpClient.post("$BASE_URL/${request.model.id}:generateContent") {
                contentType(ContentType.Application.Json)
                header("x-goog-api-key", apiKey)
                setBody(body)
            }
            val response: GeminiResponse = httpResponse.body()
            val text = response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
            if (text != null) {
                AppResult.Success(LlmResponse(text = text, usage = null))
            } else {
                val reason = response.promptFeedback?.blockReason ?: "no content in response"
                AppResult.Failure(AppError.Api(httpResponse.status.value, reason))
            }
        } catch (e: Exception) {
            AppResult.Failure(AppError.Network(e))
        }
    }

    private fun LlmPart.toGeminiPart(): GeminiPart = when (this) {
        is LlmPart.Text -> GeminiPart(text = text)
        is LlmPart.Image -> GeminiPart(
            inlineData = GeminiInlineData(
                mimeType = "image/jpeg",
                data = Base64.encodeToString(jpegBytes, Base64.NO_WRAP),
            ),
        )
    }
}
