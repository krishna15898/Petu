package com.example.petu.core.integrations.fitbit

import android.content.Context
import android.content.SharedPreferences
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.*
import io.ktor.http.content.OutgoingContent
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class FitbitTokenExchangeTest {
    private fun savedGrant(): SharedPreferences = RuntimeEnvironment.getApplication()
        .getSharedPreferences("fitbit-exchange-${UUID.randomUUID()}", Context.MODE_PRIVATE).apply {
            edit().putString("fitbit_access_token", "previous-synthetic-access")
                .putString("fitbit_refresh_token", "previous-synthetic-refresh")
                .putString("fitbit_user_id", "previous-synthetic-user")
                .putLong("fitbit_expires_at", 42L).commit()
        }

    private fun client(engine: MockEngine) = HttpClient(engine) {
        install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) }
    }

    @Test fun retiredEndpointReportsMigrationBeforeDecodingAndPreservesTheSavedGrant() = runBlocking {
        for (body in listOf("""{"errors":[{"errorType":"gone","message":"Legacy Fitbit API retired"}],"success":false}""", "Gone")) {
            val prefs = savedGrant()
            val before = prefs.all.toMap()
            var calls = 0
            val client = client(MockEngine {
                calls++
                respond(body, HttpStatusCode.Gone, headersOf(HttpHeaders.ContentType, "application/json"))
            })
            try {
                val result = FitbitAuthRepositoryImpl(client, prefs).exchangeCodeForToken("synthetic-code", "synthetic-verifier")
                assertTrue("Expected retirement guidance, received: ${result.exceptionOrNull()?.message}",
                    result.exceptionOrNull() is FitbitServiceRetiredException)
                assertTrue(result.exceptionOrNull()!!.message!!.contains("Google Health"))
                assertEquals(1, calls)
                assertEquals(before, prefs.all)
            } finally { client.close() }
        }
    }

    @Test fun rejectedCodesAndClientsGiveSafeGuidanceWithoutEchoingFitbitMessages() = runBlocking {
        val cases = listOf(
            """{"errors":[{"errorType":"invalid_grant","message":"Authorization code private-synthetic-code is invalid"}]}""" to "expired or was already used",
            """{"error":"invalid_grant","error_description":"private-synthetic-code"}""" to "expired or was already used",
            """{"errors":[{"errorType":"invalid_client","message":"private-synthetic-code"}]}""" to "couldn't verify this Petu build",
            """{"error":"unauthorized_client","error_description":"private-synthetic-code"}""" to "couldn't verify this Petu build",
            """{"error":"access_denied","error_description":"private-synthetic-code"}""" to "wasn't granted",
        )
        for ((body, guidance) in cases) {
            val prefs = savedGrant()
            val before = prefs.all.toMap()
            var calls = 0
            val client = client(MockEngine {
                calls++
                respond(body, HttpStatusCode.BadRequest, headersOf(HttpHeaders.ContentType, "application/json"))
            })
            try {
                val error = FitbitAuthRepositoryImpl(client, prefs).exchangeCodeForToken("code", "verifier").exceptionOrNull()!!
                assertTrue(error.message, error.message!!.contains(guidance))
                assertFalse(error.stackTraceToString().contains("private-synthetic-code"))
                assertEquals(1, calls)
                assertEquals(before, prefs.all)
            } finally { client.close() }
        }
    }

    @Test fun rateLimitsOutagesAndNonJsonErrorsFailOnceWithoutChangingCredentials() = runBlocking {
        for ((status, text) in listOf(HttpStatusCode.TooManyRequests to "limiting", HttpStatusCode.ServiceUnavailable to "temporarily unavailable",
            HttpStatusCode.BadRequest to "try connecting again")) {
            val prefs = savedGrant()
            val before = prefs.all.toMap()
            var calls = 0
            val client = client(MockEngine {
                calls++
                respond("<html>private-synthetic-code</html>", status, headersOf(HttpHeaders.ContentType, "text/html"))
            })
            try {
                val error = FitbitAuthRepositoryImpl(client, prefs).exchangeCodeForToken("code", "verifier").exceptionOrNull()!!
                assertTrue(error.message, error.message!!.contains(text))
                assertFalse(error.stackTraceToString().contains("private-synthetic-code"))
                assertEquals(1, calls)
                assertEquals(before, prefs.all)
            } finally { client.close() }
        }
    }

    @Test fun incompleteSuccessfulResponseNeverLeaksParserDetailsOrReplacesCredentials() = runBlocking {
        for (body in listOf("""{"access_token":"private-partial-token"}""", "not JSON")) {
            val prefs = savedGrant()
            val before = prefs.all.toMap()
            val client = client(MockEngine { respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json")) })
            try {
                val error = FitbitAuthRepositoryImpl(client, prefs).exchangeCodeForToken("code", "verifier").exceptionOrNull()!!
                assertEquals("Couldn't complete your Fitbit connection. Please try connecting again.", error.message)
                assertNull(error.cause)
                assertFalse(error.message!!.contains("Fields"))
                assertEquals(before, prefs.all)
            } finally { client.close() }
        }
    }

    @Test fun successfulExchangeUsesPkceAndSavesOnlyACompleteValidGrant() = runBlocking {
        val valid = """{"access_token":"new-synthetic-access","refresh_token":"new-synthetic-refresh","user_id":"new-synthetic-user","scope":"nutrition","token_type":"Bearer","expires_in":3600}"""
        for ((body, success) in listOf(valid to true, valid.replace("new-synthetic-access", " ") to false,
            valid.replace("\"expires_in\":3600", "\"expires_in\":0") to false,
            valid.replace("new-synthetic-refresh", "") to false)) {
            val prefs = savedGrant()
            val before = prefs.all.toMap()
            var calls = 0
            val client = client(MockEngine { request ->
                calls++
                assertEquals("https://api.fitbit.com/oauth2/token", request.url.toString())
                assertNull(request.headers[HttpHeaders.Authorization])
                val form = parseQueryString((request.body as OutgoingContent.ByteArrayContent).bytes().decodeToString())
                assertEquals("authorization_code", form["grant_type"])
                assertEquals("synthetic-code+plus", form["code"])
                assertEquals("synthetic-verifier", form["code_verifier"])
                assertEquals(FitbitAuthRepositoryImpl.REDIRECT_URI, form["redirect_uri"])
                assertFalse(form.contains("client_secret"))
                respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
            })
            try {
                val beforeTime = System.currentTimeMillis()
                assertEquals(success, FitbitAuthRepositoryImpl(client, prefs).exchangeCodeForToken("synthetic-code+plus", "synthetic-verifier").isSuccess)
                assertEquals(1, calls)
                if (success) {
                    assertEquals("new-synthetic-access", prefs.getString("fitbit_access_token", null))
                    assertEquals("new-synthetic-refresh", prefs.getString("fitbit_refresh_token", null))
                    assertEquals("new-synthetic-user", prefs.getString("fitbit_user_id", null))
                    assertTrue(prefs.getLong("fitbit_expires_at", 0) >= beforeTime + 3_600_000)
                } else assertEquals(before, prefs.all)
            } finally { client.close() }
        }
    }

    @Test fun cancelledExchangePropagatesAndPreservesCredentials() = runBlocking {
        val prefs = savedGrant()
        val before = prefs.all.toMap()
        val client = client(MockEngine { throw CancellationException("Synthetic cancellation") })
        try {
            try {
                FitbitAuthRepositoryImpl(client, prefs).exchangeCodeForToken("code", "verifier")
                fail("Expected cancellation")
            } catch (_: CancellationException) { }
            assertEquals(before, prefs.all)
        } finally { client.close() }
    }
}
