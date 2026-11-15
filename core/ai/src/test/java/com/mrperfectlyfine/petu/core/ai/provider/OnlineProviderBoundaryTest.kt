package com.mrperfectlyfine.petu.core.ai.provider

import com.mrperfectlyfine.petu.core.ai.catalog.ModelInfo
import com.mrperfectlyfine.petu.core.ai.keys.ApiKeyStore
import com.mrperfectlyfine.petu.core.ai.provider.anthropic.AnthropicProvider
import com.mrperfectlyfine.petu.core.ai.provider.gemini.GeminiProvider
import com.mrperfectlyfine.petu.core.ai.provider.openai.OpenAiProvider
import com.mrperfectlyfine.petu.core.ai.provider.openaicompat.OpenAiCompatProvider
import com.mrperfectlyfine.petu.core.common.ApiFailureReason
import com.mrperfectlyfine.petu.core.common.AppError
import com.mrperfectlyfine.petu.core.common.AppResult
import com.mrperfectlyfine.petu.core.common.toUserMessage
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.int
import io.ktor.http.content.OutgoingContent
import io.ktor.http.content.TextContent
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import java.io.IOException

/** Real adapter/HTTP/decoder boundaries; synthetic keys and inputs, no live calls. */
class OnlineProviderBoundaryTest {
    private val ids = listOf(ProviderId.GEMINI, ProviderId.OPENAI, ProviderId.ANTHROPIC, ProviderId.OPENAI_COMPAT)
    private val privateText = "synthetic-private-input-and-key"
    private data class Reply(val status: Int = 200, val body: String)

    private suspend fun exercise(
        id: ProviderId,
        replies: List<Reply> = emptyList(),
        missingKey: Boolean = false,
        exception: Exception? = null,
        limit: Int = 4096,
        schema: JsonObject? = null,
        observe: ((JsonObject) -> Unit)? = null,
        verify: (AppResult<LlmResponse>, Int) -> Unit,
    ) {
        var calls = 0
        val engine = MockEngine { request ->
            calls++
            observe?.let { inspect ->
                val text = when (val body = request.body) {
                    is TextContent -> body.text
                    is OutgoingContent.ByteArrayContent -> body.bytes().toString(Charsets.UTF_8)
                    else -> error("Expected serialized JSON body")
                }
                inspect(Json.parseToJsonElement(text).jsonObject)
            }
            exception?.let { throw it }
            val reply = replies.getOrNull(calls - 1) ?: error("Unexpected extra $id request")
            respond(reply.body, HttpStatusCode.fromValue(reply.status), headersOf(HttpHeaders.ContentType, "application/json"))
        }
        val client = HttpClient(engine) {
            install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true; encodeDefaults = true }) }
        }
        val keys = mock<ApiKeyStore>()
        whenever(keys.getKey(any())).thenReturn(if (missingKey) null else privateText)
        whenever(keys.getOpenAiCompatBaseUrl()).thenReturn("https://synthetic.example/v1")
        val provider = when (id) {
            ProviderId.GEMINI -> GeminiProvider(client, keys)
            ProviderId.OPENAI -> OpenAiProvider(client, keys)
            ProviderId.ANTHROPIC -> AnthropicProvider(client, keys)
            ProviderId.OPENAI_COMPAT -> OpenAiCompatProvider(client, keys)
            else -> error("Unexpected provider")
        }
        try {
            verify(provider.generate(LlmRequest(ModelInfo("test-model", id, "Test model", false),
                system = "Return JSON", parts = listOf(LlmPart.Text(privateText)), jsonSchema = schema, maxOutputTokens = limit)), calls)
        } finally {
            client.close()
        }
    }

    private fun replies(id: ProviderId, body: String) =
        if (id == ProviderId.OPENAI) listOf(Reply(body = """{"id":"synthetic-response","status":"completed"}"""), Reply(body = body))
        else listOf(Reply(body = body))

    @Test fun everySupportingProviderReceivesItsTaskOutputLimitWithAndWithoutSchema() = runBlocking {
        for (id in ids) for (structured in listOf(false, true)) {
            exercise(id, listOf(Reply(503, "{}")), limit = 73,
                schema = if (structured) buildJsonObject { put("type", "object") } else null,
                observe = { body ->
                    val limit = when (id) {
                        ProviderId.GEMINI -> body.getValue("generationConfig").jsonObject.getValue("maxOutputTokens")
                        ProviderId.OPENAI -> body.getValue("max_output_tokens")
                        else -> body.getValue("max_tokens")
                    }
                    assertEquals(id.name, 73, limit.jsonPrimitive.int)
                    if (id == ProviderId.GEMINI && structured)
                        assertEquals("object", body.getValue("generationConfig").jsonObject.getValue("responseSchema").jsonObject.getValue("type").jsonPrimitive.content)
                }) { result, calls -> assertTrue(result is AppResult.Failure); assertEquals(1, calls) }
        }
    }

    @Test fun httpFailuresAreClassifiedBeforeDecodingWithoutRetry() = runBlocking {
        for (id in ids) for ((status, body, reason) in listOf(
            Triple(401, "<html>$privateText</html>", ApiFailureReason.KEY_REJECTED),
            Triple(429, """{"error":{"code":"insufficient_quota","message":"$privateText"}}""", ApiFailureReason.QUOTA_EXHAUSTED),
            Triple(429, "not-json", ApiFailureReason.RATE_LIMITED),
            Triple(503, "not-json", ApiFailureReason.SERVER_BUSY),
            Triple(404, "not-json", ApiFailureReason.MODEL_UNAVAILABLE),
        )) {
            exercise(id, listOf(Reply(status, body))) { result, calls ->
                val error = (result as AppResult.Failure).error as AppError.Api
                assertEquals(id.name, reason, error.reason)
                assertEquals(status, error.status)
                assertNull(error.message)
                assertFalse(error.toUserMessage().contains(privateText))
                assertEquals(1, calls)
            }
        }
    }

    @Test fun openAiRetrievalFailureKeepsActualHttpReason() = runBlocking {
        exercise(ProviderId.OPENAI, listOf(Reply(body = """{"id":"synthetic-response"}"""),
            Reply(403, "not-json"))) { result, calls ->
            assertEquals(ApiFailureReason.ACCESS_DENIED, ((result as AppResult.Failure).error as AppError.Api).reason)
            assertEquals(2, calls)
        }
    }

    @Test fun malformedAndEmptySuccessfulRepliesAreParsingFailures() = runBlocking {
        for (id in ids) for (body in listOf("not-json", "{}")) {
            exercise(id, replies(id, body)) { result, calls ->
                assertTrue("$id $body", result is AppResult.Failure && result.error is AppError.Parsing)
                assertEquals(if (id == ProviderId.OPENAI) 2 else 1, calls)
                assertFalse((result as AppResult.Failure).error.toUserMessage().contains(privateText))
            }
        }
        exercise(ProviderId.OPENAI, listOf(Reply(body = "{}"))) { result, calls ->
            assertTrue(result is AppResult.Failure && result.error is AppError.Parsing)
            assertEquals(1, calls)
        }
    }

    @Test fun partialOutputAndRefusalsCannotBecomeSuccess() = runBlocking {
        val partial = mapOf(
            ProviderId.GEMINI to """{"candidates":[{"finishReason":"MAX_TOKENS","content":{"parts":[{"text":"{}"}]}}]}""",
            ProviderId.OPENAI to """{"status":"incomplete","output":[{"type":"message","content":[{"type":"output_text","text":"{}"}]}]}""",
            ProviderId.ANTHROPIC to """{"stop_reason":"max_tokens","content":[{"type":"text","text":"{}"}]}""",
            ProviderId.OPENAI_COMPAT to """{"choices":[{"finish_reason":"length","message":{"content":"{}"}}]}""",
        )
        val refusals = mapOf(
            ProviderId.GEMINI to """{"candidates":[{"finishReason":"SAFETY","content":{"parts":[{"text":"{}"}]}}]}""",
            ProviderId.OPENAI to """{"output":[{"type":"message","content":[{"type":"refusal","refusal":"$privateText"}]}]}""",
            ProviderId.ANTHROPIC to """{"stop_reason":"refusal","content":[{"type":"text","text":"$privateText"}]}""",
            ProviderId.OPENAI_COMPAT to """{"choices":[{"finish_reason":"content_filter","message":{"refusal":"$privateText"}}]}""",
        )
        for (id in ids) {
            exercise(id, replies(id, partial.getValue(id))) { result, _ ->
                assertTrue(id.name, result is AppResult.Failure && result.error is AppError.Parsing)
            }
            exercise(id, replies(id, refusals.getValue(id))) { result, _ ->
                val error = (result as AppResult.Failure).error as AppError.Api
                assertEquals(id.name, ApiFailureReason.CONTENT_BLOCKED, error.reason)
                assertFalse(error.toUserMessage().contains(privateText))
            }
        }
        exercise(ProviderId.OPENAI, listOf(Reply(body = """{"id":"synthetic-response","status":"incomplete"}"""))) { result, calls ->
            assertTrue(result is AppResult.Failure && result.error is AppError.Parsing)
            assertEquals(1, calls)
        }
    }

    @Test fun validCompletedOutputPreservesAllTextParts() = runBlocking {
        val bodies = mapOf(
            ProviderId.GEMINI to """{"candidates":[{"finishReason":"STOP","content":{"parts":[{"text":"{"},{"text":"}"}]}}]}""",
            ProviderId.OPENAI to """{"status":"completed","output":[{"type":"reasoning","id":"synthetic-reasoning"},{"type":"message","content":[{"type":"output_text","text":"{"},{"type":"output_text","text":"}"}]}]}""",
            ProviderId.ANTHROPIC to """{"stop_reason":"end_turn","content":[{"type":"text","text":"{"},{"type":"text","text":"}"}]}""",
            ProviderId.OPENAI_COMPAT to """{"choices":[{"finish_reason":"stop","message":{"content":"{}"}}]}""",
        )
        for (id in ids) exercise(id, replies(id, bodies.getValue(id))) { result, calls ->
            assertEquals(id.name, "{}", (result as AppResult.Success).value.text)
            assertEquals(if (id == ProviderId.OPENAI) 2 else 1, calls)
        }
    }

    @Test fun claudeReasoningBlocksFailWithSafeExplicitRetryGuidance() = runBlocking {
        for (block in listOf(
            """{"type":"thinking","thinking":"$privateText","signature":"$privateText"}""",
            """{"type":"redacted_thinking","data":"$privateText"}""",
        )) {
            exercise(ProviderId.ANTHROPIC, listOf(Reply(body =
                """{"stop_reason":"end_turn","content":[$block,{"type":"text","text":"{}"}]}"""))) { result, calls ->
                val error = (result as AppResult.Failure).error
                assertEquals(AppError.Llm.UnsupportedReasoningResponse, error)
                assertTrue(error.toUserMessage().contains("Claude"))
                assertTrue(error.toUserMessage().contains("Retry"))
                assertFalse(error.toUserMessage().contains(privateText))
                assertEquals(1, calls)
            }
        }
    }

    @Test fun missingRequiredKeysNeverMakeRequests() = runBlocking {
        for (id in ids.filter { it != ProviderId.OPENAI_COMPAT }) exercise(id, missingKey = true) { result, calls ->
            assertEquals(ApiFailureReason.KEY_MISSING, ((result as AppResult.Failure).error as AppError.Api).reason)
            assertEquals(0, calls)
        }
    }

    @Test fun transportFailuresDifferFromMalformedRepliesAndDoNotLeakInput() = runBlocking {
        for (id in ids) exercise(id, exception = IOException(privateText)) { result, calls ->
            assertTrue(id.name, result is AppResult.Failure && result.error is AppError.Network)
            assertEquals(1, calls)
            assertFalse((result as AppResult.Failure).error.toUserMessage().contains(privateText))
        }
    }

    @Test fun cancellationPropagatesAtTheProviderBoundary() = runBlocking {
        for (id in ids) {
            try {
                exercise(id, exception = CancellationException("cancel synthetic request")) { _, _ ->
                    fail("$id swallowed cancellation")
                }
                fail("$id swallowed cancellation")
            } catch (_: CancellationException) {
                // A cancelled worker cannot save an ordinary failed-analysis result.
            }
        }
    }
}
