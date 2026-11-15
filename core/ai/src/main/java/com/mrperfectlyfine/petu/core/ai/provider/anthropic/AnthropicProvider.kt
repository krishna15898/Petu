package com.mrperfectlyfine.petu.core.ai.provider.anthropic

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
import io.ktor.http.isSuccess
import io.ktor.http.ContentType
import io.ktor.http.contentType
import javax.inject.Inject

private const val BASE_URL = "https://api.anthropic.com/v1/messages"
private const val ANTHROPIC_VERSION = "2023-06-01"

class AnthropicProvider @Inject constructor(
    @AiHttpClient private val httpClient: HttpClient,
    private val apiKeyStore: ApiKeyStore,
) : LlmProvider {

    override val id: ProviderId = ProviderId.ANTHROPIC

    override suspend fun generate(request: LlmRequest): AppResult<LlmResponse> {
        val apiKey = apiKeyStore.getKey(ProviderId.ANTHROPIC)
            ?: return AppResult.Failure(AppError.Api(401, null, ApiFailureReason.KEY_MISSING))

        val body = AnthropicRequest(
            model = request.model.id,
            maxTokens = request.maxOutputTokens,
            system = request.system,
            messages = listOf(AnthropicMessage(role = "user", content = request.parts.map { it.toContentBlock() })),
            outputConfig = request.jsonSchema?.let { AnthropicOutputConfig(format = AnthropicOutputFormat(schema = it)) },
        )

        return try {
            val httpResponse = httpClient.post(BASE_URL) {
                header("x-api-key", apiKey)
                header("anthropic-version", ANTHROPIC_VERSION)
                contentType(ContentType.Application.Json)
                setBody(body)
            }
            if (!httpResponse.status.isSuccess()) {
                return AppResult.Failure(httpResponse.toAiError())
            }
            val response: AnthropicResponse = httpResponse.body()
            if (response.error != null) {
                return AppResult.Failure(httpResponse.toAiError())
            }
            if (response.stopReason == "refusal") {
                return AppResult.Failure(AppError.Api(200, null, ApiFailureReason.CONTENT_BLOCKED))
            }
            if (response.content?.any { it is AnthropicThinkingBlock || it is AnthropicRedactedThinkingBlock } == true) {
                return AppResult.Failure(AppError.Llm.UnsupportedReasoningResponse)
            }
            if (response.stopReason != null && response.stopReason !in setOf("end_turn", "stop_sequence")) {
                return AppResult.Failure(AppError.Parsing(null))
            }
            val text = response.content?.filterIsInstance<AnthropicTextBlock>()?.joinToString("") { it.text }
            if (!text.isNullOrBlank()) {
                AppResult.Success(LlmResponse(text = text, usage = null))
            } else {
                AppResult.Failure(AppError.Parsing(null))
            }
        } catch (e: Exception) {
            AppResult.Failure(aiProviderException(e))
        }
    }

    private fun LlmPart.toContentBlock(): AnthropicContentBlock = when (this) {
        is LlmPart.Text -> AnthropicTextBlock(text = text)
        is LlmPart.Image -> AnthropicImageBlock(
            source = AnthropicImageSource(data = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)),
        )
    }
}
