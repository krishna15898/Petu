package com.mrperfectlyfine.petu.core.ai.provider.chatgpt

import com.mrperfectlyfine.petu.core.ai.catalog.ModelCatalog
import com.mrperfectlyfine.petu.core.ai.provider.*
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test

class ChatGptStreamTest {
    private val delta = "data: {\"type\":\"response.output_text.delta\",\"delta\":\"{\\\"value\\\":\\\"₹🍎\\\"}\"}\n\n"
    private val done = "data: {\"type\":\"response.completed\",\"response\":{\"status\":\"completed\"}}\n\n"
    private fun rejected(block: () -> Unit) { try { block(); fail("Incomplete stream accepted") } catch (_: Exception) { } }

    @Test fun `successful response handles split events and every SSE newline format`() {
        for (newline in listOf("\n", "\r\n", "\r")) {
            val parser = ChatGptStream()
            (delta + done).replace("\n", newline).forEach { parser.feed(it.toString()) }
            assertEquals("{\"value\":\"₹🍎\"}", parser.finish())
        }
    }

    @Test fun `done marker deltas failures and incomplete events cannot yield a result`() {
        for (terminal in listOf("", "data: [DONE]\n\n", "data: {\"type\":\"response.failed\"}\n\n", "data: {\"type\":\"response.incomplete\"}\n\n", "data: {\"type\":\"error\"}\n\n", "data: malformed\n\n")) {
            rejected { ChatGptStream().apply { feed(delta + terminal) }.finish() }
        }
        rejected { ChatGptStream().apply { feed(done) }.finish() }
    }

    @Test fun `multiline data comments and unknown events retain valid output`() {
        val parser = ChatGptStream()
        parser.feed(": heartbeat\n\ndata: {\"type\":\"response.created\"}\n\n")
        parser.feed(delta.replace(",\"delta\"", ",\ndata: \"delta\"") + done)
        assertEquals("{\"value\":\"₹🍎\"}", parser.finish())
    }

    @Test fun `streaming quota codes have the same plan guidance as HTTP errors`() {
        for (payload in listOf(
            """{"type":"response.failed","response":{"error":{"code":"subscription_sharing_usage_limit_exceeded"}}}""",
            """{"type":"error","error":{"code":"subscription_sharing_usage_limit_exceeded"}}""",
            """{"type":"error","code":"subscription_sharing_usage_limit_exceeded"}""",
        )) {
            try { ChatGptStream().feed("data: $payload\n\n"); fail("Quota failure accepted") }
            catch (error: ChatGptException) {
                assertFalse(error.retryable)
                assertEquals(429, error.status)
                assertEquals(ChatGptAccountRepository.remoteError(429, "subscription_sharing_usage_limit_exceeded").safeMessage, error.safeMessage)
            }
        }
        try { ChatGptStream().feed("data: {\"type\":\"response.failed\"}\n\n"); fail("Failure accepted") }
        catch (error: ChatGptException) { assertEquals(503, error.status) }
    }

    @Test fun `plan request uses a namespaced account model without billed API parameters`() {
        val model = requireNotNull(ModelCatalog.find("chatgpt/gpt-6-sol"))
        val schema = buildJsonObject { put("type", "object") }
        val body = ChatGptProvider.body(LlmRequest(model, "Analyze a meal", listOf(LlmPart.Text("apple")), schema))
        assertEquals("gpt-6-sol", body.string("model"))
        assertEquals(false, body["store"]?.jsonPrimitive?.boolean)
        assertEquals(true, body["stream"]?.jsonPrimitive?.boolean)
        assertTrue(body.string("instructions")!!.contains(schema.toString()))
        assertFalse(body.containsKey("text"))
        assertFalse(body.containsKey("max_output_tokens"))
        assertFalse(body.containsKey("temperature"))
        assertEquals(ProviderId.CHATGPT, ModelCatalog.find("chatgpt/future-account-model")?.provider)
        assertFalse(ModelCatalog.find("chatgpt/future-account-model")!!.supportsVision)
        assertNull(ModelCatalog.find("chatgpt/"))
    }
}
