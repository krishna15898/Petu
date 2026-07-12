package com.example.petu.core.ai.provider.anthropic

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

private const val BASE_URL = "https://api.anthropic.com/v1/messages"
private const val ANTHROPIC_VERSION = "2023-06-01"

class AnthropicProvider @Inject constructor(
    @AiHttpClient private val httpClient: HttpClient,
    private val apiKeyStore: ApiKeyStore,
) : LlmProvider {

    override val id: ProviderId = ProviderId.ANTHROPIC

    override suspend fun generate(request: LlmRequest): AppResult<LlmResponse> {
        val apiKey = apiKeyStore.getKey(ProviderId.ANTHROPIC)
            ?: return AppResult.Failure(AppError.Api(401, "No Anthropic API key configured"))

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
            val response: AnthropicResponse = httpResponse.body()
            if (response.error != null) {
                return AppResult.Failure(AppError.Api(httpResponse.status.value, response.error.message))
            }
            val text = response.content?.filterIsInstance<AnthropicTextBlock>()?.firstOrNull()?.text
            if (text != null) {
                AppResult.Success(LlmResponse(text = text, usage = null))
            } else {
                AppResult.Failure(AppError.Api(httpResponse.status.value, "No content in Anthropic response"))
            }
        } catch (e: Exception) {
            AppResult.Failure(AppError.Network(e))
        }
    }

    private fun LlmPart.toContentBlock(): AnthropicContentBlock = when (this) {
        is LlmPart.Text -> AnthropicTextBlock(text = text)
        is LlmPart.Image -> AnthropicImageBlock(
            source = AnthropicImageSource(data = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)),
        )
    }
}
