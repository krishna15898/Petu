package com.mrperfectlyfine.petu.core.ai.provider

import com.mrperfectlyfine.petu.core.ai.catalog.ModelInfo
import com.mrperfectlyfine.petu.core.ai.keys.ApiKeyStore
import com.mrperfectlyfine.petu.core.ai.provider.openaicompat.OpenAiCompatProvider
import com.mrperfectlyfine.petu.core.common.AppResult
import com.mrperfectlyfine.petu.core.common.toUserMessage
import com.mrperfectlyfine.petu.core.security.KeyVault
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.get
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class CompatibleEndpointTest {
    @Test fun invalidRestoredEndpointCannotSendAndRedirectCannotReplayPrivatePost() = runBlocking {
        val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("synthetic-endpoint", 0)
        val vault = mock<KeyVault>()
        whenever(vault.forNamespace("ai_provider_keys")).thenReturn(prefs)
        val keys = ApiKeyStore(vault)
        val id = ProviderId.OPENAI_COMPAT
        keys.setKey(id, "fixture-auth-marker")
        val request = LlmRequest(
            ModelInfo("test-model", id, "Test model", false),
            system = null,
            parts = listOf(LlmPart.Text("fixture-prompt-marker")),
            maxOutputTokens = 32,
        )
        val engine = MockEngine {
            respond("fixture-response-marker", HttpStatusCode.TemporaryRedirect,
                headersOf(HttpHeaders.Location, "http://other.example.test/copy"))
        }
        HttpClient(engine) { install(ContentNegotiation) { json() } }.use { client ->
            val provider = OpenAiCompatProvider(client, keys)
            for (url in listOf("http://host.test", "https://user@host.test", "https://host.test/?secret=value")) {
                prefs.edit().putString("openai_compat_base_url", url).commit()
                assertTrue(provider.generate(request) is AppResult.Failure)
            }
            assertTrue(engine.requestHistory.isEmpty())
            assertTrue(keys.setOpenAiCompatBaseUrl("https://host.test/v1/a%2Fb/"))
            val result = provider.generate(request) as AppResult.Failure
            val sent = engine.requestHistory.single()
            assertEquals("https://host.test/v1/a%2Fb/chat/completions", sent.url.toString())
            assertEquals("Bearer fixture-auth-marker", sent.headers[HttpHeaders.Authorization])
            val diagnostics = ShadowLog.getLogs().joinToString { it.msg + it.throwable?.stackTraceToString() }
            for (marker in listOf("fixture-auth-marker", "fixture-prompt-marker", "fixture-response-marker")) {
                assertFalse(marker in result.error.toUserMessage())
                assertFalse(marker in diagnostics)
            }
        }
    }

    @Test fun downloadGetRefusesCleartextRedirectButFollowsSecureCdn() = runBlocking {
        val engine = MockEngine { request ->
            if (request.url.host == "origin.test") {
                respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "https://cdn.test/file"))
            } else {
                respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "http://cleartext.test/file"))
            }
        }
        HttpClient(engine).use { client ->
            assertEquals(HttpStatusCode.Found, client.get("https://origin.test/model").status)
            assertEquals(listOf("origin.test", "cdn.test"), engine.requestHistory.map { it.url.host })
        }
    }
}
