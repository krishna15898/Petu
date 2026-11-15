package com.mrperfectlyfine.petu.core.ai.provider.openai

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
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.isSuccess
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
            ?: return AppResult.Failure(AppError.Api(401, null, ApiFailureReason.KEY_MISSING))

        val body = OpenAiCreateRequest(
            maxOutputTokens = request.maxOutputTokens,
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
            if (!createHttpResponse.status.isSuccess()) {
                return AppResult.Failure(createHttpResponse.toAiError())
            }
            val createResponse: OpenAiCreateResponse = createHttpResponse.body()

            createResponse.error?.let {
                return AppResult.Failure(createHttpResponse.toAiError())
            }
            if (createResponse.status != null && createResponse.status != "completed") {
                return AppResult.Failure(AppError.Parsing(null))
            }
            val responseId = createResponse.id
                ?: return AppResult.Failure(AppError.Parsing(null))

            val getHttpResponse = httpClient.get("$BASE_URL/$responseId") {
                header("Authorization", "Bearer $apiKey")
            }
            if (!getHttpResponse.status.isSuccess()) {
                return AppResult.Failure(getHttpResponse.toAiError())
            }
            val getResponse: OpenAiGetResponse = getHttpResponse.body()

            if (getResponse.error != null) {
                return AppResult.Failure(getHttpResponse.toAiError())
            }
            if (getResponse.status != null && getResponse.status != "completed") {
                return AppResult.Failure(AppError.Parsing(null))
            }
            val content = getResponse.output
                ?.filterIsInstance<OpenAiOutputMessage>()
                ?.flatMap { it.content }
            if (content?.any { it is OpenAiRefusal } == true) {
                return AppResult.Failure(AppError.Api(200, null, ApiFailureReason.CONTENT_BLOCKED))
            }
            val text = content?.filterIsInstance<OpenAiOutputText>()?.joinToString("") { it.text }

            if (!text.isNullOrBlank()) {
                AppResult.Success(LlmResponse(text = text, usage = null))
            } else {
                AppResult.Failure(AppError.Parsing(null))
            }
        } catch (e: Exception) {
            AppResult.Failure(aiProviderException(e))
        }
    }

    private fun LlmPart.toContentPart(): OpenAiContentPart = when (this) {
        is LlmPart.Text -> OpenAiInputText(text = text)
        is LlmPart.Image -> OpenAiInputImage(
            imageUrl = "data:image/jpeg;base64,${Base64.encodeToString(jpegBytes, Base64.NO_WRAP)}",
        )
    }
}
