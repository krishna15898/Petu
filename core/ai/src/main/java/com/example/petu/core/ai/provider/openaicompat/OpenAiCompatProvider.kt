package com.example.petu.core.ai.provider.openaicompat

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

/**
 * Chat-Completions shape against a user-configured base URL + key - satisfies "any API"
 * (DeepSeek, Groq, Together, a local Ollama/llama.cpp server, etc.) without app changes.
 */
class OpenAiCompatProvider @Inject constructor(
    @AiHttpClient private val httpClient: HttpClient,
    private val apiKeyStore: ApiKeyStore,
) : LlmProvider {

    override val id: ProviderId = ProviderId.OPENAI_COMPAT

    override suspend fun generate(request: LlmRequest): AppResult<LlmResponse> {
        val baseUrl = apiKeyStore.getOpenAiCompatBaseUrl()
            ?: return AppResult.Failure(AppError.Api(0, "No OpenAI-compatible base URL configured"))
        val apiKey = apiKeyStore.getKey(ProviderId.OPENAI_COMPAT)

        val messages = buildList {
            request.system?.let { add(ChatMessage(role = "system", content = listOf(ChatTextPart(it)))) }
            add(ChatMessage(role = "user", content = request.parts.map { it.toContentPart() }))
        }
        val body = ChatCompletionRequest(
            model = request.model.id,
            messages = messages,
            responseFormat = request.jsonSchema?.let { ChatResponseFormat(jsonSchema = ChatJsonSchema(schema = it)) },
        )

        return try {
            val httpResponse = httpClient.post("${baseUrl.trimEnd('/')}/chat/completions") {
                apiKey?.let { header("Authorization", "Bearer $it") }
                contentType(ContentType.Application.Json)
                setBody(body)
            }
            val response: ChatCompletionResponse = httpResponse.body()
            if (response.error != null) {
                return AppResult.Failure(AppError.Api(httpResponse.status.value, response.error.message))
            }
            val text = response.choices?.firstOrNull()?.message?.content
            if (text != null) {
                AppResult.Success(LlmResponse(text = text, usage = null))
            } else {
                AppResult.Failure(AppError.Api(httpResponse.status.value, "No content in response"))
            }
        } catch (e: Exception) {
            AppResult.Failure(AppError.Network(e))
        }
    }

    private fun LlmPart.toContentPart(): ChatContentPart = when (this) {
        is LlmPart.Text -> ChatTextPart(text = text)
        is LlmPart.Image -> ChatImagePart(
            imageUrl = ChatImageUrl(url = "data:image/jpeg;base64,${Base64.encodeToString(jpegBytes, Base64.NO_WRAP)}"),
        )
    }
}
