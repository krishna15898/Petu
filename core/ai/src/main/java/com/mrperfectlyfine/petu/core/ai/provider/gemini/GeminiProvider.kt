package com.mrperfectlyfine.petu.core.ai.provider.gemini

import android.util.Base64
import com.mrperfectlyfine.petu.core.ai.di.AiHttpClient
import com.mrperfectlyfine.petu.core.ai.keys.ApiKeyStore
import com.mrperfectlyfine.petu.core.ai.provider.LlmPart
import com.mrperfectlyfine.petu.core.ai.provider.LlmProvider
import com.mrperfectlyfine.petu.core.ai.provider.LlmRequest
import com.mrperfectlyfine.petu.core.ai.provider.LlmResponse
import com.mrperfectlyfine.petu.core.ai.provider.ProviderId
import com.mrperfectlyfine.petu.core.ai.provider.toAiError
import com.mrperfectlyfine.petu.core.ai.provider.aiProviderException
import com.mrperfectlyfine.petu.core.common.ApiFailureReason
import com.mrperfectlyfine.petu.core.common.AppError
import com.mrperfectlyfine.petu.core.common.AppResult
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import javax.inject.Inject

private const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta/models"

class GeminiProvider @Inject constructor(
    @AiHttpClient private val httpClient: HttpClient,
    private val apiKeyStore: ApiKeyStore,
) : LlmProvider {

    override val id: ProviderId = ProviderId.GEMINI

    override suspend fun generate(request: LlmRequest): AppResult<LlmResponse> {
        val apiKey = apiKeyStore.getKey(ProviderId.GEMINI)
            ?: return AppResult.Failure(AppError.Api(401, null, ApiFailureReason.KEY_MISSING))

        // Systeminstruction-only turns (with no text alongside inline image data in
        // `contents`) are rejected by the API with a 400 - fold the system prompt into
        // a leading text part instead, matching the shape the old GeminiAnalyzerImpl sent.
        val turnParts = buildList {
            request.system?.let { add(GeminiPart(text = it)) }
            addAll(request.parts.map { it.toGeminiPart() })
        }
        val body = GeminiRequest(
            contents = listOf(GeminiContent(parts = turnParts)),
            generationConfig = GeminiGenerationConfig(
                maxOutputTokens = request.maxOutputTokens,
                responseMimeType = request.jsonSchema?.let { "application/json" },
                responseSchema = request.jsonSchema,
            ),
        )

        return try {
            val httpResponse = httpClient.post("$BASE_URL/${request.model.id}:generateContent") {
                contentType(ContentType.Application.Json)
                header("x-goog-api-key", apiKey)
                setBody(body)
            }
            if (!httpResponse.status.isSuccess()) {
                return AppResult.Failure(httpResponse.toAiError())
            }
            val response: GeminiResponse = httpResponse.body()
            val candidate = response.candidates?.firstOrNull()
            val blocked = response.promptFeedback?.blockReason != null ||
                candidate?.finishReason in setOf("SAFETY", "BLOCKLIST", "PROHIBITED_CONTENT", "RECITATION", "SPII")
            if (blocked) return AppResult.Failure(AppError.Api(200, null, ApiFailureReason.CONTENT_BLOCKED))
            if (candidate?.finishReason != null && candidate.finishReason != "STOP") {
                return AppResult.Failure(AppError.Parsing(null))
            }
            val text = candidate?.content?.parts?.mapNotNull { it.text }?.joinToString("")
            if (!text.isNullOrBlank()) {
                AppResult.Success(LlmResponse(text = text, usage = null))
            } else {
                AppResult.Failure(AppError.Parsing(null))
            }
        } catch (e: Exception) {
            AppResult.Failure(aiProviderException(e))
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
