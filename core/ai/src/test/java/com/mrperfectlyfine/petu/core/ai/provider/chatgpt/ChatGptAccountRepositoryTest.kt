package com.mrperfectlyfine.petu.core.ai.provider.chatgpt

import android.content.Context
import android.content.SharedPreferences
import com.mrperfectlyfine.petu.core.ai.catalog.ModelCatalog
import com.mrperfectlyfine.petu.core.ai.provider.LlmPart
import com.mrperfectlyfine.petu.core.ai.provider.LlmRequest
import com.mrperfectlyfine.petu.core.common.AppError
import com.mrperfectlyfine.petu.core.common.AppResult
import com.mrperfectlyfine.petu.core.common.toUserMessage
import com.mrperfectlyfine.petu.core.security.KeyVault
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.*
import io.ktor.http.*
import io.ktor.http.content.TextContent
import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.writeByte
import java.net.Socket
import java.net.URI
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import org.mockito.kotlin.*

class ChatGptAccountRepositoryTest {
    private val context = mock<Context> { on { packageName } doReturn "com.mrperfectlyfine.petu.preview" }
    private val fixture = SignedIdentityFixture()
    private val scopes = SCOPES.split(' ')
    private val discovery = """{"issuer":"$ISSUER","authorization_endpoint":"$ISSUER/authorize","token_endpoint":"$ISSUER/token","jwks_uri":"$ISSUER/keys","revocation_endpoint":"$ISSUER/revoke"}"""
    private val catalog = """{"models":[{"slug":"future-account-model","display_name":"Available Model","visibility":"list"},{"slug":"hidden-model","display_name":"Hidden","visibility":"hide"}]}"""
    private fun session(expired: Boolean = false) = AccountSession("test-subject", null, "test@example.invalid",
        Credentials("synthetic-access", "synthetic-refresh", if (expired) 0 else System.currentTimeMillis() + 600_000), scopes, true)

    private class Storage(initial: StoredAccount) {
        var bytes = Json.encodeToString(StoredAccount.serializer(), initial)
        val prefs = mock<SharedPreferences>()
        val editor = mock<SharedPreferences.Editor>()
        val vault = mock<KeyVault>()
        init {
            whenever(vault.forSensitiveNamespace(any())).thenReturn(prefs)
            whenever(prefs.getString(eq("account"), isNull())).thenAnswer { bytes }
            whenever(prefs.edit()).thenReturn(editor)
            whenever(editor.putString(eq("account"), anyOrNull())).thenAnswer { bytes = it.getArgument(1); editor }
            whenever(editor.commit()).thenReturn(true)
        }
        fun read() = Json.decodeFromString<StoredAccount>(bytes)
    }
    private fun storage(session: AccountSession? = session(), clientId: String? = "registered-client") = Storage(StoredAccount("urn:uuid:test-device", clientId, session))
    private fun body(token: String? = null, granted: String = SCOPES) = buildJsonObject {
        put("access_token", "synthetic-rotated-access"); put("refresh_token", "synthetic-rotated-refresh")
        put("expires_in", 300); put("token_type", "Bearer"); put("scope", granted)
        token?.let { put("id_token", it) }
    }.toString()

    @Test fun `refresh rotation survives a signing key outage and restart without consuming the grant twice`() = runBlocking {
        val storage = storage(session(expired = true))
        var refreshes = 0
        var keysAvailable = false
        val token = fixture.token(System.currentTimeMillis(), nonce = null)
        val client = HttpClient(MockEngine { request ->
            when (request.url.encodedPath) {
                "/.well-known/openid-configuration" -> respond(discovery)
                "/token" -> { refreshes++; respond(body(token)) }
                "/keys" -> if (keysAvailable) respond(fixture.keys.toString()) else respond("unavailable", HttpStatusCode.ServiceUnavailable)
                "/v1/models" -> {
                    assertEquals("Bearer synthetic-rotated-access", request.headers[HttpHeaders.Authorization])
                    respond(catalog)
                }
                else -> error("Unexpected route")
            }
        })
        try {
            val first = ChatGptAccountRepository(storage.vault, client, context)
            assertTrue(first.refreshModels() is AppResult.Failure)
            assertEquals("synthetic-rotated-refresh", storage.read().session?.pending?.credentials?.refreshToken)
            assertEquals("synthetic-refresh", storage.read().session?.credentials?.refreshToken)
            assertEquals(1, refreshes)
            keysAvailable = true
            val restarted = ChatGptAccountRepository(storage.vault, client, context)
            assertTrue(restarted.refreshModels() is AppResult.Success)
            assertEquals(1, refreshes)
            assertNull(storage.read().session?.pending)
            assertEquals("synthetic-rotated-refresh", storage.read().session?.credentials?.refreshToken)
            assertEquals(listOf("chatgpt/future-account-model"), restarted.state.value.models.map { it.id })
        } finally { client.close() }
    }

    @Test fun `refresh cannot switch account identity or use unverified credentials`() = runBlocking {
        val storage = storage(session(expired = true))
        val client = HttpClient(MockEngine { request -> when (request.url.encodedPath) {
            "/.well-known/openid-configuration" -> respond(discovery)
            "/token" -> respond(body(fixture.token(System.currentTimeMillis(), nonce = null) { put("sub", "other-account") }))
            "/keys" -> respond(fixture.keys.toString())
            else -> error("Unverified access token used")
        } })
        try {
            val repo = ChatGptAccountRepository(storage.vault, client, context)
            val result = repo.refreshModels()
            assertTrue(result is AppResult.Failure)
            assertEquals("test-subject", storage.read().session?.subject)
        } finally { client.close() }
    }

    @Test fun `checkpoint older than access and ID token expiry renews its verified rotated grant`() = runBlocking {
        val now = System.currentTimeMillis()
        val receipt = now - 600_000
        val pending = PendingRefresh(Credentials("expired-checkpoint-access", "checkpoint-refresh", now - 300_000),
            scopes, fixture.token(receipt, nonce = null), receipt)
        val storage = storage(session(expired = true).copy(pending = pending))
        var refreshes = 0
        val client = HttpClient(MockEngine { request -> when (request.url.encodedPath) {
            "/.well-known/openid-configuration" -> respond(discovery)
            "/keys" -> respond(fixture.keys.toString())
            "/token" -> {
                refreshes++
                assertEquals("checkpoint-refresh", parseQueryString((request.body as TextContent).text)["refresh_token"])
                respond(body(fixture.token(now, nonce = null)))
            }
            "/v1/models" -> {
                assertEquals("Bearer synthetic-rotated-access", request.headers[HttpHeaders.Authorization])
                respond(catalog)
            }
            else -> error("Unexpected route")
        } })
        try {
            val repo = ChatGptAccountRepository(storage.vault, client, context)
            assertTrue(repo.refreshModels() is AppResult.Success)
            assertEquals(1, refreshes)
            assertNull(storage.read().session?.pending)
        } finally { client.close() }
    }

    @Test fun `first sign in exchanges issued registration with exact redirect and validated identity`() = runBlocking {
        val storage = storage(null, "orphaned-registration-from-old-sign-out")
        var nonce: String? = null
        var redirect: String? = null
        val client = HttpClient(MockEngine { request -> when (request.url.encodedPath) {
            "/.well-known/openid-configuration" -> respond(discovery)
            "/token" -> {
                val fields = parseQueryString((request.body as TextContent).text)
                assertEquals("issued-client", fields["client_id"])
                assertEquals(redirect, fields["redirect_uri"])
                assertEquals("authorization_code", fields["grant_type"])
                // Fixture audience must match the issued registration, not the dynamic entry point.
                respond(body(fixture.token(System.currentTimeMillis(), nonce) { put("aud", "issued-client") }))
            }
            "/keys" -> respond(fixture.keys.toString())
            "/v1/models" -> respond(catalog)
            else -> error("Unexpected route")
        } })
        try {
            val repo = ChatGptAccountRepository(storage.vault, client, context)
            val result = repo.signIn(true) { url ->
                val params = parseQueryString(URI(url).rawQuery)
                assertEquals("dynamic_agent_client", params["client_id"])
                assertEquals("urn:uuid:test-device", params["ext_agent_host_id"])
                assertEquals("S256", params["code_challenge_method"])
                nonce = params["nonce"]
                redirect = params["redirect_uri"]
                val target = URI(requireNotNull(redirect))
                Socket("127.0.0.1", target.port).use { socket ->
                    // Send without waiting for the response: signIn resumes the listener after opening the browser.
                    socket.getOutputStream().write(("GET /auth/callback?state=${params["state"]}&code=synthetic-code&client_id=issued-client HTTP/1.1\r\n" +
                        "Host: 127.0.0.1:${target.port}\r\n\r\n").toByteArray())
                    socket.getOutputStream().flush()
                }
            }
            assertTrue(result is AppResult.Success)
            assertEquals("issued-client", storage.read().clientId)
            assertTrue(repo.state.value.planAllowed)
        } finally { client.close() }
    }

    @Test fun `identity only login cannot send AI input or promise free plan inference`() = runBlocking {
        val storage = storage(session().copy(scopes = listOf("openid", "profile")))
        var requests = 0
        val client = HttpClient(MockEngine { requests++; error("Account without plan scope must not send AI data") })
        try {
            val repo = ChatGptAccountRepository(storage.vault, client, context)
            assertTrue(repo.state.value.connected)
            assertFalse(repo.state.value.planAllowed)
            assertTrue(repo.refreshModels() is AppResult.Failure)
            assertEquals(0, requests)
        } finally { client.close() }
    }

    @Test fun `OAuth invalid grant clears unusable credentials and preserves registration`() = runBlocking {
        val storage = storage(session(expired = true))
        var refreshes = 0
        var requests = 0
        val client = HttpClient(MockEngine { request -> requests++; when (request.url.encodedPath) {
            "/.well-known/openid-configuration" -> respond(discovery)
            "/token" -> { refreshes++; respond("""{"error":"invalid_grant","error_description":"synthetic private detail"}""", HttpStatusCode.BadRequest) }
            else -> error("Expired credentials used")
        } })
        try {
            val repo = ChatGptAccountRepository(storage.vault, client, context)
            val result = repo.refreshModels() as AppResult.Failure
            assertTrue(result.error.toUserMessage().contains("Reconnect"))
            assertFalse(result.error.toUserMessage().contains("synthetic private detail"))
            assertFalse((result.error as AppError.Llm.AccountAccess).retryable)
            assertEquals(1, refreshes)
            assertNull(storage.read().session?.credentials)
            assertNull(storage.read().session?.pending)
            assertEquals("registered-client", storage.read().clientId)
            assertFalse(repo.state.value.planAllowed)
            assertTrue(repo.refreshModels() is AppResult.Failure)
            assertEquals(2, requests)
        } finally { client.close() }
    }

    @Test fun `rejected registration requires new consent without losing the verified account binding`() = runBlocking {
        val storage = storage(session(expired = true))
        val client = HttpClient(MockEngine { request -> when (request.url.encodedPath) {
            "/.well-known/openid-configuration" -> respond(discovery)
            "/token" -> respond("""{"error":"invalid_client"}""", HttpStatusCode.BadRequest)
            else -> error("Rejected registration used")
        } })
        try {
            val repo = ChatGptAccountRepository(storage.vault, client, context)
            assertTrue(repo.refreshModels() is AppResult.Failure)
            assertNull(storage.read().clientId)
            assertNull(storage.read().session?.credentials)
            assertEquals("test-subject", storage.read().session?.subject)
            assertFalse(repo.state.value.planAllowed)
        } finally { client.close() }
    }

    @Test fun `quota failure stays on ChatGPT and shows account guidance rather than API key guidance`() = runBlocking {
        val storage = storage()
        var requests = 0
        val client = HttpClient(MockEngine { request ->
            requests++
            assertEquals("api.openai.com", request.url.host)
            assertEquals("/v1/responses", request.url.encodedPath)
            respond("""{"error":{"code":"subscription_sharing_usage_limit_exceeded"}}""", HttpStatusCode.TooManyRequests)
        })
        try {
            val repo = ChatGptAccountRepository(storage.vault, client, context)
            val provider = ChatGptProvider(repo, client)
            val request = LlmRequest(requireNotNull(ModelCatalog.find("chatgpt/gpt-6-sol")), null, listOf(LlmPart.Text("apple")))
            val result = provider.generate(request) as AppResult.Failure
            assertTrue(result.error is AppError.Llm.AccountAccess)
            assertFalse((result.error as AppError.Llm.AccountAccess).retryable)
            assertTrue(result.error.toUserMessage().contains("ChatGPT plan limit"))
            assertEquals(1, requests)
        } finally { client.close() }
    }

    @Test fun `provider reads UTF8 streaming completion and rejects interrupted output`() = runBlocking {
        val storage = storage()
        var terminal = "data: {\"type\":\"response.completed\"}\n\n"
        val delta = "data: {\"type\":\"response.output_text.delta\",\"delta\":\"₹🍎\"}\n\n"
        var newline = "\n"
        val writers = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val client = HttpClient(MockEngine {
            val channel = ByteChannel(autoFlush = true)
            val bytes = (delta + terminal).replace("\n", newline).toByteArray(Charsets.UTF_8)
            writers.launch {
                try { for (byte in bytes) { channel.writeByte(byte); delay(1) } }
                finally { channel.close() }
            }
            respond(channel, headers = headersOf(HttpHeaders.ContentType, "text/event-stream"))
        })
        try {
            val repo = ChatGptAccountRepository(storage.vault, client, context)
            val provider = ChatGptProvider(repo, client)
            val request = LlmRequest(requireNotNull(ModelCatalog.find("chatgpt/gpt-6-sol")), null, listOf(LlmPart.Text("apple")))
            for (format in listOf("\n", "\r\n", "\r")) {
                newline = format
                val result = provider.generate(request)
                assertTrue("Streaming failed for ${format.toByteArray().toList()}: $result", result is AppResult.Success)
                assertEquals("₹🍎", (result as AppResult.Success).value.text)
            }
            terminal = "data: [DONE]\n\n"
            assertTrue(provider.generate(request) is AppResult.Failure)
        } finally { writers.cancel(); client.close() }
    }

    @Test fun `disconnect deletes local credentials before revocation and invalidates existing leases`() = runBlocking {
        val storage = storage()
        val client = HttpClient(MockEngine { request ->
            assertNull(storage.read().session)
            when (request.url.encodedPath) {
                "/.well-known/openid-configuration" -> respond(discovery)
                "/revoke" -> respond("failed", HttpStatusCode.ServiceUnavailable)
                else -> error("Unexpected route")
            }
        })
        try {
            val repo = ChatGptAccountRepository(storage.vault, client, context)
            val lease = repo.access()
            assertTrue(repo.disconnect() is AppResult.Failure)
            assertNull(storage.read().session)
            assertNull(storage.read().clientId)
            assertFalse(repo.state.value.connected)
            try { repo.requireCurrent(lease); fail("Stale credentials accepted") } catch (_: ChatGptException) { }
        } finally { client.close() }
    }
    @Test fun `identity only OAuth succeeds without model discovery and routine reconnect does not force consent`() = runBlocking {
        val storage = storage()
        var nonce: String? = null
        var models = 0
        val client = HttpClient(MockEngine { request -> when (request.url.encodedPath) {
            "/.well-known/openid-configuration" -> respond(discovery)
            "/token" -> respond(buildJsonObject {
                put("id_token", fixture.token(System.currentTimeMillis(), nonce))
                put("scope", "openid profile email")
            }.toString())
            "/keys" -> respond(fixture.keys.toString())
            "/v1/models" -> { models++; error("Identity-only login must not discover models") }
            else -> error("Unexpected route")
        } })
        try {
            val repo = ChatGptAccountRepository(storage.vault, client, context)
            val result = repo.signIn(true) { url ->
                val params = parseQueryString(URI(url).rawQuery)
                assertNull(params["prompt"])
                nonce = params["nonce"]
                val target = URI(requireNotNull(params["redirect_uri"]))
                Socket("127.0.0.1", target.port).use { socket ->
                    socket.getOutputStream().write(("GET /auth/callback?state=${params["state"]}&code=synthetic-code HTTP/1.1\r\n" +
                        "Host: 127.0.0.1:${target.port}\r\n\r\n").toByteArray())
                    socket.getOutputStream().flush()
                }
            }
            assertTrue(result is AppResult.Success)
            assertTrue(repo.state.value.connected)
            assertFalse(repo.state.value.planAllowed)
            assertEquals(0, models)
        } finally { client.close() }
    }

    @Test fun `valid access token is used until server earliest refresh time`() = runBlocking {
        val now = System.currentTimeMillis()
        val storage = storage(session().copy(credentials = Credentials("still-valid", "refresh", now + 30_000, now + 20_000)))
        var requests = 0
        val client = HttpClient(MockEngine { request ->
            requests++
            assertEquals("/v1/models", request.url.encodedPath)
            assertEquals("Bearer still-valid", request.headers[HttpHeaders.Authorization])
            respond(catalog)
        })
        try {
            assertTrue(ChatGptAccountRepository(storage.vault, client, context).refreshModels() is AppResult.Success)
            assertEquals(1, requests)
        } finally { client.close() }
    }

    @Test fun `caller cancellation finishes rotation but never starts inference`() = runBlocking {
        val storage = storage(session(expired = true))
        val requested = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()
        var refreshes = 0
        val client = HttpClient(MockEngine { request -> when (request.url.encodedPath) {
            "/.well-known/openid-configuration" -> respond(discovery)
            "/token" -> { refreshes++; requested.complete(Unit); finish.await(); respond(body()) }
            else -> error("Cancelled caller started another request")
        } })
        try {
            val repo = ChatGptAccountRepository(storage.vault, client, context)
            val caller = launch { repo.refreshModels() }
            requested.await()
            caller.cancel()
            finish.complete(Unit)
            caller.join()
            assertEquals(1, refreshes)
            assertEquals("synthetic-rotated-refresh", storage.read().session?.credentials?.refreshToken)
        } finally { client.close() }
    }

    @Test fun `generic throttling shows retry guidance but does not repeat the request`() = runBlocking {
        var requests = 0
        val client = HttpClient(MockEngine { requests++; respond("""{"error":{"code":"rate_limit_exceeded"}}""", HttpStatusCode.TooManyRequests) })
        try {
            val provider = ChatGptProvider(ChatGptAccountRepository(storage().vault, client, context), client)
            val result = provider.generate(LlmRequest(requireNotNull(ModelCatalog.find("chatgpt/gpt-6-sol")), null,
                listOf(LlmPart.Text("apple")))) as AppResult.Failure
            assertTrue(result.error.toUserMessage().contains("too many requests"))
            assertEquals(1, requests)
        } finally { client.close() }
    }

    @Test fun `rejected reconnect code preserves the existing valid connection`() = runBlocking {
        val storage = storage()
        val previous = storage.read()
        var exchanges = 0
        val client = HttpClient(MockEngine { request -> when (request.url.encodedPath) {
            "/.well-known/openid-configuration" -> respond(discovery)
            "/token" -> {
                exchanges++
                assertEquals("authorization_code", parseQueryString((request.body as TextContent).text)["grant_type"])
                respond("""{"error":"invalid_grant"}""", HttpStatusCode.BadRequest)
            }
            else -> error("Failed reconnect continued")
        } })
        try {
            val repo = ChatGptAccountRepository(storage.vault, client, context)
            val result = repo.signIn(true) { url ->
                val params = parseQueryString(URI(url).rawQuery)
                val target = URI(requireNotNull(params["redirect_uri"]))
                Socket("127.0.0.1", target.port).use { socket ->
                    socket.getOutputStream().write(("GET /auth/callback?state=${params["state"]}&code=rejected-code HTTP/1.1\r\n" +
                        "Host: 127.0.0.1:${target.port}\r\n\r\n").toByteArray())
                    socket.getOutputStream().flush()
                }
            }
            assertTrue(result is AppResult.Failure)
            assertEquals(previous, storage.read())
            assertTrue(repo.state.value.planAllowed)
            assertEquals("synthetic-access", repo.access().token)
            assertEquals(1, exchanges)
        } finally { client.close() }
    }

}
