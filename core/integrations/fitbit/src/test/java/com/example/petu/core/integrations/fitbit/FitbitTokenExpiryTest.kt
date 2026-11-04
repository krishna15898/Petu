package com.example.petu.core.integrations.fitbit

import android.content.SharedPreferences
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.*
import io.ktor.http.content.OutgoingContent
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.util.Locale
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class FitbitTokenExpiryTest {
    private class Storage(expired: Boolean) {
        val values = mutableMapOf<String, Any>("fitbit_access_token" to "synthetic-access", "fitbit_refresh_token" to "synthetic-refresh",
            "fitbit_expires_at" to if (expired) 0L else System.currentTimeMillis() + 600_000)
        val prefs = mock<SharedPreferences>()
        val editor = mock<SharedPreferences.Editor>()
        init {
            whenever(prefs.getString(any(), anyOrNull())).thenAnswer { values[it.getArgument<String>(0)] as? String }
            whenever(prefs.getLong(any(), any())).thenAnswer { values[it.getArgument<String>(0)] as? Long ?: 0L }
            whenever(prefs.edit()).thenReturn(editor)
            whenever(editor.putString(any(), anyOrNull())).thenAnswer { values[it.getArgument(0)] = it.getArgument<String>(1); editor }
            whenever(editor.putLong(any(), any())).thenAnswer { values[it.getArgument(0)] = it.getArgument<Long>(1); editor }
            whenever(editor.remove(any())).thenAnswer { values.remove(it.getArgument<String>(0)); editor }
        }
    }
    private val tokenBody = """{"access_token":"rotated-access","refresh_token":"rotated-refresh","expires_in":3600,"scope":"nutrition","token_type":"Bearer","user_id":"user"}"""
    private fun client(engine: MockEngine) = HttpClient(engine) { install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) } }

    @Test fun foodDateUsesIsoGregorianDigitsAndTheMealsLocalDayInEveryLocale() = runBlocking {
        val originalLocale = Locale.getDefault()
        val originalZone = TimeZone.getDefault()
        try {
            val timestamp = Instant.parse("2026-11-01T22:45:00Z").toEpochMilli()
            for (locale in listOf("ar-EG", "th-TH")) {
                Locale.setDefault(Locale.forLanguageTag(locale))
                for ((zone, expected) in listOf("Asia/Kolkata" to "2026-11-02", "America/Los_Angeles" to "2026-11-01")) {
                    TimeZone.setDefault(TimeZone.getTimeZone(zone))
                    val storage = Storage(expired = false)
                    val client = client(MockEngine { request ->
                        val body = (request.body as OutgoingContent.ByteArrayContent).bytes().decodeToString()
                        assertEquals("$locale/$zone", expected, parseQueryString(body)["date"])
                        respond("""{"foodLog":{"logId":99}}""", HttpStatusCode.Created,
                            headersOf(HttpHeaders.ContentType, "application/json"))
                    })
                    try {
                        assertEquals(99L, FitbitAuthRepositoryImpl(client, storage.prefs)
                            .logFood(FitbitFoodLogEntry("Meal", timestamp, emptyMap())).getOrThrow())
                    } finally { client.close() }
                }
            }
        } finally {
            Locale.setDefault(originalLocale)
            TimeZone.setDefault(originalZone)
        }
    }

    @Test fun alreadyDeletedLogIsSuccessfulForBackgroundCleanup() = runBlocking {
        val storage = Storage(expired = false)
        val client = client(MockEngine { respond("", HttpStatusCode.NotFound) })
        assertTrue(FitbitAuthRepositoryImpl(client, storage.prefs).deleteFoodLog(7).isSuccess)
        client.close()
    }

    @Test fun expiredTokenIsRenewedBeforeOneExplicitApiAttempt() = runBlocking {
        val storage = Storage(expired = true)
        val paths = mutableListOf<String>()
        val client = client(MockEngine { request ->
            paths += request.url.encodedPath
            if (request.url.encodedPath.contains("oauth2")) respond(tokenBody, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
            else { assertEquals("Bearer rotated-access", request.headers[HttpHeaders.Authorization]); respond("", HttpStatusCode.NoContent) }
        })
        val repo = FitbitAuthRepositoryImpl(client, storage.prefs)
        assertTrue(repo.deleteFoodLog(7).isSuccess)
        assertEquals(2, paths.size)
        assertTrue((storage.values["fitbit_expires_at"] as Long) > System.currentTimeMillis())
        assertTrue(repo.deleteFoodLog(8).isSuccess)
        assertEquals(3, paths.size)
        client.close()
    }

    @Test fun failedApiIsNeverReplayedAndLaterUserAttemptCanRenew() = runBlocking {
        val storage = Storage(expired = false)
        var refreshes = 0; var deletes = 0
        val client = client(MockEngine { request ->
            if (request.url.encodedPath.contains("oauth2")) {
                refreshes++
                respond(tokenBody, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
            } else {
                deletes++
                respond("", if (deletes == 1) HttpStatusCode.Unauthorized else HttpStatusCode.NoContent)
            }
        })
        val repo = FitbitAuthRepositoryImpl(client, storage.prefs)
        assertTrue(repo.deleteFoodLog(7).isFailure)
        assertEquals(1, deletes)
        assertEquals(0, refreshes)
        assertTrue(repo.deleteFoodLog(7).isSuccess)
        assertEquals(2, deletes)
        assertEquals(1, refreshes)
        client.close()
    }

    @Test fun refreshOutageStopsBeforeApiAndPreservesGrantForAnExplicitAttempt() = runBlocking {
        val storage = Storage(expired = true)
        var refreshes = 0; var deletes = 0
        val client = client(MockEngine { request ->
            if (request.url.encodedPath.contains("oauth2")) { refreshes++; respond("", HttpStatusCode.ServiceUnavailable) }
            else { deletes++; respond("", HttpStatusCode.NoContent) }
        })
        assertTrue(FitbitAuthRepositoryImpl(client, storage.prefs).deleteFoodLog(7).isFailure)
        assertEquals(1, refreshes)
        assertEquals(0, deletes)
        assertEquals("synthetic-refresh", storage.values["fitbit_refresh_token"])
        client.close()
    }

    @Test fun retiredCreateDeleteAndRefreshNeverReplayOrClearStoredGrants() = runBlocking {
        for ((expired, create) in listOf(false to false, false to true, true to false, true to true)) {
            val storage = Storage(expired)
            val before = storage.values.toMap()
            val paths = mutableListOf<String>()
            val client = client(MockEngine { request ->
                paths += request.url.encodedPath
                respond("""{"errors":[{"errorType":"gone","message":"Retired API"}]}""", HttpStatusCode.Gone,
                    headersOf(HttpHeaders.ContentType, "application/json"))
            })
            try {
                val repo = FitbitAuthRepositoryImpl(client, storage.prefs)
                val result = if (create) repo.logFood(FitbitFoodLogEntry("Synthetic meal", 1L, emptyMap())) else repo.deleteFoodLog(7)
                assertTrue(result.exceptionOrNull() is FitbitServiceRetiredException)
                assertEquals(1, paths.size)
                assertEquals(expired, paths.single().contains("oauth2/token"))
                assertEquals(before, storage.values)
            } finally { client.close() }
        }
    }

    @Test fun rejectedRefreshStillClearsAnInvalidGrantWithoutSendingTheFoodRequest() = runBlocking {
        for ((status, body) in listOf(
            HttpStatusCode.BadRequest to """{"error":"invalid_grant"}""",
            HttpStatusCode.BadRequest to """{"errors":[{"errorType":"other"},{"errorType":"invalid_grant"}]}""",
            HttpStatusCode.Unauthorized to "not JSON",
        )) {
            val storage = Storage(expired = true)
            var calls = 0
            val client = client(MockEngine { request ->
                calls++
                assertTrue(request.url.encodedPath.contains("oauth2/token"))
                respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
            })
            try {
                val result = FitbitAuthRepositoryImpl(client, storage.prefs).deleteFoodLog(7)
                assertTrue(result.exceptionOrNull()!!.message!!.contains("session has expired"))
                assertEquals(1, calls)
                assertNull(storage.values["fitbit_access_token"])
                assertNull(storage.values["fitbit_refresh_token"])
            } finally { client.close() }
        }
    }

    @Test fun rejectedCreateExpiresTokenWithoutReplayAndNextExplicitCreateRenews() = runBlocking {
        val storage = Storage(expired = false)
        var refreshes = 0; var creates = 0
        val client = client(MockEngine { request ->
            if (request.url.encodedPath.contains("oauth2")) {
                refreshes++
                respond(tokenBody, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
            } else {
                creates++
                if (creates == 1) respond("not JSON", HttpStatusCode.Unauthorized)
                else {
                    assertEquals("Bearer rotated-access", request.headers[HttpHeaders.Authorization])
                    respond("""{"foodLog":{"logId":99}}""", HttpStatusCode.Created, headersOf(HttpHeaders.ContentType, "application/json"))
                }
            }
        })
        val repo = FitbitAuthRepositoryImpl(client, storage.prefs)
        val entry = FitbitFoodLogEntry("Meal", System.currentTimeMillis(), emptyMap())
        assertTrue(repo.logFood(entry).isFailure)
        assertEquals(1, creates)
        assertEquals(0, refreshes)
        assertEquals(0L, storage.values["fitbit_expires_at"])
        assertEquals(99L, repo.logFood(entry).getOrThrow())
        assertEquals(2, creates)
        assertEquals(1, refreshes)
        client.close()
    }
}
