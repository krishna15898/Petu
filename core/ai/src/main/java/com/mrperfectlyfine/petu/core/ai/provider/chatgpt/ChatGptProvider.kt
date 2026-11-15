package com.mrperfectlyfine.petu.core.ai.provider.chatgpt

import com.mrperfectlyfine.petu.core.ai.catalog.ModelCatalog
import com.mrperfectlyfine.petu.core.ai.provider.*
import com.mrperfectlyfine.petu.core.common.AppError
import com.mrperfectlyfine.petu.core.common.AppResult
import io.ktor.client.HttpClient
import io.ktor.client.request.*
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.*
import io.ktor.utils.io.readUTF8Line
import java.util.Base64
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.serialization.json.*

class ChatGptProvider @Inject constructor(
    private val account: ChatGptAccountRepository,
    @param:ChatGptHttpClient private val client: HttpClient,
) : LlmProvider {
    override val id = ProviderId.CHATGPT

    override suspend fun generate(request: LlmRequest): AppResult<LlmResponse> {
        if (request.parts.any { it is LlmPart.Image } && !request.model.supportsVision)
            return AppResult.Failure(AppError.Llm.UnsupportedCapability("image input", request.model.displayName))
        return try {
            val lease = account.access()
            account.requireCurrent(lease)
            val result = client.preparePost("$RESOURCE/responses") {
                bearerAuth(lease.token)
                contentType(ContentType.Application.Json)
                accept(ContentType.Text.EventStream)
                setBody(body(request).toString())
            }.execute { response ->
                if (response.status.value !in 200..299) throw ChatGptAccountRepository.remoteError(response)
                val type = response.headers[HttpHeaders.ContentType]?.substringBefore(';')?.trim()?.lowercase()
                if (type != null && type != "text/event-stream") throw ChatGptException("ChatGPT did not return a response stream. Please retry.")
                val parser = ChatGptStream()
                val channel = response.bodyAsChannel()
                try {
                    while (!parser.completed) {
                        currentCoroutineContext().ensureActive()
                        account.requireCurrent(lease)
                        // Suspend without Ktor 2.x's blocking Java adapter, which
                        // references coroutines internals removed in 1.10.x.
                        // The channel reader preserves split UTF-8 and CR/LF lines.
                        val line = channel.readUTF8Line(4 * 1024 * 1024) ?: break
                        parser.feed(line + "\n")
                    }
                    parser.finish()
                } finally {
                    channel.cancel(null)
                }
            }
            account.requireCurrent(lease)
            AppResult.Success(LlmResponse(result, null))
        } catch (e: CancellationException) { throw e } catch (e: Exception) {
            AppResult.Failure(ChatGptAccountRepository.safeError(e))
        }
    }

    companion object {
        internal fun body(request: LlmRequest): JsonObject = buildJsonObject {
            require(request.model.provider == ProviderId.CHATGPT)
            put("model", request.model.id.removePrefix(ModelCatalog.CHATGPT_PREFIX))
            put("store", false)
            put("stream", true)
            // Direct plan inference has a smaller parameter surface than billed
            // API inference. Ask for the task schema in instructions rather than
            // guessing support for text.format/max_output_tokens/temperature.
            val instructions = listOfNotNull(request.system, request.jsonSchema?.let {
                "Return valid JSON only, matching this schema exactly. Do not use Markdown. Schema: $it"
            }).joinToString("\n\n")
            if (instructions.isNotBlank()) put("instructions", instructions)
            putJsonArray("input") {
                addJsonObject {
                    put("role", "user")
                    if (request.parts.none { it is LlmPart.Image }) {
                        put("content", request.parts.filterIsInstance<LlmPart.Text>().joinToString("\n") { it.text })
                    } else {
                        putJsonArray("content") {
                            request.parts.forEach { part ->
                                addJsonObject {
                                    when (part) {
                                        is LlmPart.Text -> { put("type", "input_text"); put("text", part.text) }
                                        is LlmPart.Image -> {
                                            put("type", "input_image")
                                            put("image_url", "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(part.jpegBytes))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
