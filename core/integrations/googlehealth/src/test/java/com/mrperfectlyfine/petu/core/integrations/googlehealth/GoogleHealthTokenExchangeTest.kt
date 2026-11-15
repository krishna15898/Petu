package com.mrperfectlyfine.petu.core.integrations.googlehealth

import io.ktor.client.engine.mock.respond
import io.ktor.http.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class GoogleHealthTokenExchangeTest {
    @Test fun retiredFitbitCredentialsNeverEstablishAGoogleConnection() = runBlocking {
        HealthFixture { error("No request before explicit Google authorization") }.use { f ->
            f.prefs.edit().putString("fitbit_access_token", "synthetic-old-token")
                .putString("fitbit_refresh_token", "synthetic-old-refresh").putString("fitbit_user_id", "OLD123").commit()
            assertFalse(f.repository.observeLinked().first())
            assertNull(f.repository.getAccessToken())
            assertTrue(f.accounts.isEmpty())
        }
    }

    @Test fun partialConsentAndMissingCredentialsFailBeforeIdentityOrReplacingTheGrant() = runBlocking {
        HealthFixture { error("Partial authorization must not be used") }.use { f ->
            f.linked(); val before = f.prefs.all
            for (scopes in listOf(emptySet(), setOf(GoogleHealthConfig.NUTRITION_WRITE), setOf(GoogleHealthConfig.NUTRITION_READ))) {
                assertTrue(f.repository.connect("new@example.test", "synthetic-access", scopes).isFailure)
                assertEquals(before, f.prefs.all)
            }
            assertTrue(f.repository.connect("", "synthetic-access", GoogleHealthConfig.SCOPES).isFailure)
            assertTrue(f.repository.connect("new@example.test", "", GoogleHealthConfig.SCOPES).isFailure)
            assertEquals(before, f.prefs.all)
        }
    }

    @Test fun unlinkedAccountPermissionsRateLimitsOutagesAndNonJsonErrorsAreSafeAndFailOnce() = runBlocking {
        for ((status, reason) in listOf(400 to "ACCOUNT_NOT_LINKED", 403 to "SERVICE_DISABLED", 401 to "REJECTED", 429 to "LIMIT", 503 to "OUTAGE")) {
            ShadowLog.clear()
            var count = 0
            HealthFixture {
                count++
                respond("""{"error":{"message":"synthetic-secret-must-not-leak","details":[{"reason":"$reason"}]}}""",
                    HttpStatusCode.fromValue(status), headersOf(HttpHeaders.ContentType, "application/json"))
            }.use { f ->
                f.linked(); val before = f.prefs.all
                val error = f.repository.connect("new@example.test", "synthetic-access", GoogleHealthConfig.SCOPES).exceptionOrNull()!!
                assertFalse(error.message!!.contains("synthetic-secret"))
                assertEquals(before, f.prefs.all); assertEquals(1, count)
                val logs = ShadowLog.getLogsForTag("Petu").joinToString { it.msg }
                assertTrue(logs.contains("status=$status"))
                assertFalse(logs.contains("synthetic-secret"))
                assertFalse(logs.contains("synthetic-access"))
                assertFalse(logs.contains("new@example.test"))
                if (status == 400) assertTrue(error.message!!.contains("Link this Google account"))
            }
        }
        HealthFixture { respond("not-json", HttpStatusCode.BadGateway) }.use { f ->
            assertTrue(f.repository.connect("synthetic@example.test", "synthetic-access", GoogleHealthConfig.SCOPES).isFailure)
            assertFalse(f.repository.observeLinked().first())
        }
    }

    @Test fun malformedIdentityNeverLeaksDecoderDetailsOrOverwritesExistingConnection() = runBlocking {
        for (body in listOf("{}", "not-json", """{"healthUserId":"me"}""", """{"healthUserId":"../wrong"}""")) {
            HealthFixture { respond(body, HttpStatusCode.OK) }.use { f ->
                f.linked(); val before = f.prefs.all
                val error = f.repository.connect("new@example.test", "synthetic-access", GoogleHealthConfig.SCOPES).exceptionOrNull()!!
                assertFalse(error.message!!.contains(body)); assertEquals(before, f.prefs.all)
            }
        }
    }

    @Test fun nativeAuthorizationVerifiesIdentityAndStoresOnlyAccountBindingWithoutTokens() = runBlocking {
        var calls = 0
        HealthFixture { request ->
            calls++; assertEquals(HttpMethod.Get, request.method)
            assertEquals("https://health.googleapis.com/v4/users/me/identity", request.url.toString())
            assertEquals("Bearer synthetic-access", request.headers[HttpHeaders.Authorization])
            respond("""{"name":"users/me/identity","healthUserId":"new-user","legacyUserId":"OLD123"}""", HttpStatusCode.OK)
        }.use { f ->
            assertTrue(f.repository.connect("synthetic@example.test", "synthetic-access", GoogleHealthConfig.SCOPES).isSuccess)
            assertEquals(1, calls); assertTrue(f.repository.observeLinked().first())
            assertEquals("new-user", f.repository.observeUserId().first())
            assertEquals(setOf("google_account", "health_user_id"), f.prefs.all.keys)
            assertFalse(f.prefs.all.toString().contains("synthetic-access"))
            f.repository.disconnect(); assertFalse(f.repository.observeLinked().first())
            assertNull(f.repository.getAccessToken()); assertEquals(1, calls)
        }
    }

    @Test fun cancelledAuthorizationPropagatesAndPreservesExistingConnection() = runBlocking {
        HealthFixture { throw CancellationException("stopped") }.use { f ->
            f.linked(); val before = f.prefs.all
            try { f.repository.connect("new@example.test", "synthetic-access", GoogleHealthConfig.SCOPES); fail("Expected cancellation") }
            catch (_: CancellationException) { }
            assertEquals(before, f.prefs.all)
        }
    }
    @Test fun failedCredentialCommitCannotSilentlyReplaceThePreviousAccount(): Unit = runBlocking {
        HealthFixture { respond("""{"healthUserId":"new-user"}""", HttpStatusCode.OK) }.use { f ->
            f.linked(); val before = f.prefs.all; var commits = 0
            val failingStore = object : android.content.SharedPreferences by f.prefs {
                override fun edit(): android.content.SharedPreferences.Editor {
                    val editor = f.prefs.edit()
                    return object : android.content.SharedPreferences.Editor by editor {
                        override fun commit(): Boolean { editor.commit(); return ++commits > 1 }
                        override fun putString(key: String?, value: String?): android.content.SharedPreferences.Editor {
                            editor.putString(key, value); return this
                        }
                    }
                }
            }
            val repo = GoogleHealthAuthRepositoryImpl(f.client, failingStore, GoogleHealthTokenProvider { "synthetic-access" })
            assertTrue(repo.connect("new@example.test", "synthetic-access", GoogleHealthConfig.SCOPES).isFailure)
            assertEquals(2, commits); assertEquals(before, f.prefs.all)
            assertEquals("test-user", repo.observeUserId().first())
        }
    }

}
