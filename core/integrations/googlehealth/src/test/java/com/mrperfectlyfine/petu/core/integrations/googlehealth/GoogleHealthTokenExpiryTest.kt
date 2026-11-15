package com.mrperfectlyfine.petu.core.integrations.googlehealth

import io.ktor.client.engine.mock.respond
import io.ktor.http.*
import io.ktor.http.content.OutgoingContent
import java.time.Instant
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class GoogleHealthTokenExpiryTest {
    private val meal = GoogleHealthFoodLogEntry("Egg", Instant.parse("2026-11-03T20:45:12Z").toEpochMilli(),
        listOf(HealthNutrient("Calories", 75.5, "kcal"), HealthNutrient("Protein", 6.25, "g"), HealthNutrient("Sodium", 74.0, "mg")))
    private fun created() = """{"done":true,"response":{"name":"${healthName()}"}}"""

    @Test fun foodTimestampAndLocalDayRemainIsoAndQuantitiesPreserveFractionsAndUnitsInEveryLocale() = runBlocking {
        val oldLocale = Locale.getDefault(); val oldZone = TimeZone.getDefault()
        try {
            for (locale in listOf(Locale.US, Locale.forLanguageTag("ar-EG"))) {
                Locale.setDefault(locale); TimeZone.setDefault(TimeZone.getTimeZone("Asia/Kolkata"))
                HealthFixture { request ->
                    assertEquals(HttpMethod.Post, request.method)
                    assertEquals("https://health.googleapis.com/v4/users/test-user/dataTypes/nutrition-log/dataPoints", request.url.toString())
                    val log = Json.parseToJsonElement((request.body as OutgoingContent.ByteArrayContent).bytes().decodeToString()).jsonObject["nutritionLog"]!!.jsonObject
                    val interval = log["interval"]!!.jsonObject
                    assertEquals("2026-11-03T20:45:12Z", interval["startTime"]!!.jsonPrimitive.content)
                    assertEquals("19800s", interval["startUtcOffset"]!!.jsonPrimitive.content)
                    assertEquals(75.5, log["energy"]!!.jsonObject["kcal"]!!.jsonPrimitive.double, 0.0)
                    val nutrients = log["nutrients"]!!.jsonArray.associate { it.jsonObject["nutrient"]!!.jsonPrimitive.content to it.jsonObject["quantity"]!!.jsonObject["grams"]!!.jsonPrimitive.double }
                    assertEquals(6.25, nutrients["PROTEIN"]!!, 0.0); assertEquals(.074, nutrients["SODIUM"]!!, .0000001)
                    respond(created(), HttpStatusCode.OK)
                }.use { f -> f.linked(); assertEquals(healthName(), f.repository.logFood(meal).getOrThrow()) }
            }
        } finally { Locale.setDefault(oldLocale); TimeZone.setDefault(oldZone) }
    }

    @Test fun alreadyDeletedResourceIsSuccessfulForBackgroundCleanup() = runBlocking {
        HealthFixture { request ->
            assertEquals(HttpMethod.Post, request.method)
            assertTrue(request.url.encodedPath.endsWith("dataPoints:batchDelete"))
            val body = Json.parseToJsonElement((request.body as OutgoingContent.ByteArrayContent).bytes().decodeToString()).jsonObject
            assertEquals(listOf(healthName()), body["names"]!!.jsonArray.map { it.jsonPrimitive.content })
            respond("", HttpStatusCode.NotFound)
        }.use { f -> f.linked(); assertTrue(f.repository.deleteFoodLog(healthName()).isSuccess) }
    }

    @Test fun nativeProviderRenewsBeforeOneExplicitFoodRequestForThePinnedAccount() = runBlocking {
        var calls = 0
        HealthFixture { request ->
            calls++; assertEquals("Bearer renewed-token", request.headers[HttpHeaders.Authorization])
            respond(created(), HttpStatusCode.OK)
        }.use { f ->
            f.linked(); f.token = "renewed-token"
            assertTrue(f.repository.logFood(meal).isSuccess)
            assertEquals(listOf("synthetic@example.test"), f.accounts); assertEquals(1, calls)
        }
    }

    @Test fun rejectedApiIsNeverReplayedAndOnlyAnExplicitLaterAttemptRequestsAnotherToken() = runBlocking {
        var calls = 0
        HealthFixture { calls++; respond("{}", HttpStatusCode.Unauthorized) }.use { f ->
            f.linked(); val before = f.prefs.all
            assertTrue(f.repository.logFood(meal).exceptionOrNull() is HealthReconnectRequired)
            assertEquals(1, calls); assertEquals(1, f.accounts.size); assertEquals(before, f.prefs.all)
            assertEquals(listOf("synthetic-access"), f.invalidated)
            f.token = "renewed-access"
            f.repository.logFood(meal); assertEquals(2, calls); assertEquals(2, f.accounts.size)
            assertEquals(listOf("synthetic-access", "renewed-access"), f.invalidated)
        }
    }

    @Test fun renewalOutagePreservesTheConnectionAndStopsBeforeAnyFoodRequest() = runBlocking {
        HealthFixture { error("Token failure must stop before HTTP") }.use { f ->
            f.linked(); val before = f.prefs.all; f.tokenFailure = IllegalStateException("synthetic-secret")
            val error = f.repository.logFood(meal).exceptionOrNull()!!
            assertTrue(error is HealthReconnectRequired); assertFalse(error.message!!.contains("synthetic-secret"))
            assertEquals(before, f.prefs.all); assertEquals(1, f.accounts.size)
        }
    }

    @Test fun pendingMalformedAndServerFailedCreatesAreUnconfirmedAndNeverReplayed() = runBlocking {
        for ((status, body) in listOf(200 to """{"name":"operations/pending","done":false}""", 200 to "not-json", 200 to """{"done":true,"error":{}}""", 200 to """{"done":true,"error":{"code":13}}""",
            200 to """{"done":true,"response":{"name":"${healthName(user = "other")}"}}""", 503 to "{}")) {
            var calls = 0
            HealthFixture { calls++; respond(body, HttpStatusCode.fromValue(status)) }.use { f ->
                f.linked(); assertTrue(f.repository.logFood(meal).exceptionOrNull() is HealthWriteUnconfirmed)
                assertEquals(1, calls)
            }
        }
    }

    @Test fun invalidOrOtherAccountResourcesNeverReachTheFoodApi() = runBlocking {
        HealthFixture { error("Must not delete another account's meal") }.use { f ->
            f.linked()
            assertEquals("test-user", HealthFoodResource.owner(healthName(id = "point.v2~one")))
            assertTrue(f.repository.logFood(meal.copy(expectedUserId = "other")).isFailure)
            for (name in listOf("77", "users/me/dataTypes/nutrition-log/dataPoints/77", healthName(user = "other"),
                "users/test-user/dataTypes/steps/dataPoints/one", "https://attacker.test/record"))
                assertTrue(f.repository.deleteFoodLog(name).isFailure)
        }
    }

    @Test fun invalidNutrientsFailBeforeAuthorizationOrUploadAndRpcFailuresAreNotSuccess() = runBlocking {
        HealthFixture { error("Invalid quantities must not upload") }.use { f ->
            f.linked()
            for (nutrient in listOf(HealthNutrient("Protein", -1.0, "g"), HealthNutrient("Protein", Double.NaN, "g"),
                HealthNutrient("Sodium", 1.0, "IU"), HealthNutrient("Calories", 100_001.0, "kcal")))
                assertTrue(f.repository.logFood(meal.copy(nutrients = listOf(nutrient))).isFailure)
            assertTrue(f.accounts.isEmpty())
        }
        for (body in listOf("""{"done":true,"error":{"code":7,"message":"synthetic-secret"}}""", """{"done":false,"name":"operations/delete"}""")) {
            HealthFixture { respond(body, HttpStatusCode.OK) }.use { f ->
                f.linked(); val error = f.repository.deleteFoodLog(healthName()).exceptionOrNull()!!
                assertFalse(error.message!!.contains("synthetic-secret"))
            }
        }
    }
    @Test fun embeddedNotFoundCompletesIdempotentDeletion() = runBlocking {
        HealthFixture { respond("""{"done":true,"error":{"code":5,"message":"missing"}}""", HttpStatusCode.OK) }.use { f ->
            f.linked(); assertTrue(f.repository.deleteFoodLog(healthName()).isSuccess)
        }
    }

}
