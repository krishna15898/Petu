package com.example.petu.core.ai.provider.openai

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
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import javax.inject.Inject

private const val BASE_URL = "https://api.openai.com/v1/responses"

class OpenAiProvider @Inject constructor(
    @AiHttpClient private val httpClient: HttpClient,
    private val apiKeyStore: ApiKeyStore,
) : LlmProvider {

    override val id: ProviderId = ProviderId.OPENAI

    override suspend fun generate(request: LlmRequest): AppResult<LlmResponse> {
        val apiKey = apiKeyStore.getKey(ProviderId.OPENAI)
            ?: return AppResult.Failure(AppError.Api(401, "No OpenAI API key configured"))

        val body = OpenAiCreateRequest(
            model = request.model.id,
            instructions = request.system,
            input = listOf(OpenAiInputItem(role = "user", content = request.parts.map { it.toContentPart() })),
            text = request.jsonSchema?.let { OpenAiTextConfig(format = OpenAiResponseFormat(schema = it)) },
        )

        return try {
            val createHttpResponse = httpClient.post(BASE_URL) {
                header("Authorization", "Bearer $apiKey")
                contentType(ContentType.Application.Json)
                setBody(body)
            }
            val createResponse: OpenAiCreateResponse = createHttpResponse.body()

            // The HTTP client doesn't throw on non-2xx responses (see AiNetworkModule), and
            // OpenAiCreateResponse's fields are all nullable, so an error body (bad key, no
            // quota, invalid model, malformed request, ...) would otherwise silently
            // deserialize as id=null and get reported as the generic "no response id" below,
            // hiding the actual reason.
            createResponse.error?.let {
                return AppResult.Failure(
                    AppError.Api(createHttpResponse.status.value, it.message ?: it.code ?: it.type ?: "OpenAI request failed"),
                )
            }
            val responseId = createResponse.id
                ?: return AppResult.Failure(AppError.Api(createHttpResponse.status.value, "OpenAI create call returned no response id"))

            val getHttpResponse = httpClient.get("$BASE_URL/$responseId") {
                header("Authorization", "Bearer $apiKey")
            }
            val getResponse: OpenAiGetResponse = getHttpResponse.body()

            if (getResponse.error != null) {
                return AppResult.Failure(AppError.Api(getHttpResponse.status.value, getResponse.error.message))
            }
            val text = getResponse.output
                ?.filterIsInstance<OpenAiOutputMessage>()
                ?.firstOrNull()
                ?.content
                ?.filterIsInstance<OpenAiOutputText>()
                ?.firstOrNull()
                ?.text

            if (text != null) {
                AppResult.Success(LlmResponse(text = text, usage = null))
            } else {
                AppResult.Failure(AppError.Api(getHttpResponse.status.value, "No content in OpenAI response"))
            }
        } catch (e: Exception) {
            AppResult.Failure(AppError.Network(e))
        }
    }

    private fun LlmPart.toContentPart(): OpenAiContentPart = when (this) {
        is LlmPart.Text -> OpenAiInputText(text = text)
        is LlmPart.Image -> OpenAiInputImage(
            imageUrl = "data:image/jpeg;base64,${Base64.encodeToString(jpegBytes, Base64.NO_WRAP)}",
        )
    }
}
