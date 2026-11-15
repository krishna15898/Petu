package com.mrperfectlyfine.petu.core.ai.provider.openaicompat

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
            maxTokens = request.maxOutputTokens,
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
            if (!httpResponse.status.isSuccess()) {
                return AppResult.Failure(httpResponse.toAiError())
            }
            val response: ChatCompletionResponse = httpResponse.body()
            if (response.error != null) {
                return AppResult.Failure(httpResponse.toAiError())
            }
            val choice = response.choices?.firstOrNull()
            if (choice?.finishReason == "content_filter" || choice?.message?.refusal != null) {
                return AppResult.Failure(AppError.Api(200, null, ApiFailureReason.CONTENT_BLOCKED))
            }
            if (choice?.finishReason != null && choice.finishReason != "stop") {
                return AppResult.Failure(AppError.Parsing(null))
            }
            val text = choice?.message?.content
            if (!text.isNullOrBlank()) {
                AppResult.Success(LlmResponse(text = text, usage = null))
            } else {
                AppResult.Failure(AppError.Parsing(null))
            }
        } catch (e: Exception) {
            AppResult.Failure(aiProviderException(e))
        }
    }

    private fun LlmPart.toContentPart(): ChatContentPart = when (this) {
        is LlmPart.Text -> ChatTextPart(text = text)
        is LlmPart.Image -> ChatImagePart(
            imageUrl = ChatImageUrl(url = "data:image/jpeg;base64,${Base64.encodeToString(jpegBytes, Base64.NO_WRAP)}"),
        )
    }
}
