package com.mrperfectlyfine.petu.feature.nutrition.domain.service

import androidx.room.Room
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.integrations.googlehealth.GoogleHealthAuthRepository
import com.mrperfectlyfine.petu.core.integrations.googlehealth.GoogleHealthAuthRepositoryImpl
import com.mrperfectlyfine.petu.core.integrations.googlehealth.GoogleHealthTokenProvider
import com.mrperfectlyfine.petu.core.integrations.googlehealth.GoogleHealthException
import kotlinx.serialization.json.*
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import com.mrperfectlyfine.petu.feature.nutrition.data.db.AppDatabase
import com.mrperfectlyfine.petu.feature.nutrition.data.model.LoggedMeal
import com.mrperfectlyfine.petu.feature.nutrition.data.repository.RoomMealLoggerImpl
import com.mrperfectlyfine.petu.feature.nutrition.domain.model.NutrientDetail
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.*
import io.ktor.http.content.OutgoingContent
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.*
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.concurrent.Executor

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class GoogleHealthMealReplacementTest {
    private val context = RuntimeEnvironment.getApplication()
    private val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
        .allowMainThreadQueries().setQueryExecutor(Executor { it.run() })
        .setTransactionExecutor(Executor { it.run() }).build()
    private val gate = BackupStateGate(context)
    private val meals = RoomMealLoggerImpl(db.loggedMealDao(), db.savedMealDao(), mock(), gate)
    private val meal = LoggedMeal(7, "Two eggs", null, 1_760_486_400_000,
        listOf(NutrientDetail("Calories", 150.0, "kcal"), NutrientDetail("Protein", 12.0, "g")), googleHealthLogName = "users/test-user/dataTypes/nutrition-log/dataPoints/88")
    @After fun close() = db.close()

    @Test fun fullEditDeletesOldLogThenCreatesCurrentNameDateAndMacros() = runTest {
        meals.logMeal(meal)
        val prefs = context.getSharedPreferences("synthetic-fitbit", 0)
        prefs.edit().putString("google_account", "synthetic@example.test").putString("health_user_id", "test-user").commit()
        val requests = mutableListOf<Pair<HttpMethod, String>>()
        val client = HttpClient(MockEngine { request ->
            requests += request.method to request.url.encodedPath
            assertEquals("Bearer synthetic-access", request.headers[HttpHeaders.Authorization])
            if (request.url.encodedPath.endsWith("dataPoints:batchDelete")) {
                assertEquals("users/test-user/dataTypes/nutrition-log/dataPoints/88", meals.getMealById(7)!!.googleHealthLogName)
                respond("""{"done":true,"response":{}}""", HttpStatusCode.OK)
            } else {
                assertNull(meals.getMealById(7)!!.googleHealthLogName)
                assertEquals("/v4/users/test-user/dataTypes/nutrition-log/dataPoints", request.url.encodedPath)
                val payload = Json.parseToJsonElement((request.body as OutgoingContent.ByteArrayContent).bytes().decodeToString()).jsonObject["nutritionLog"]!!.jsonObject
                assertEquals("Two eggs", payload["foodDisplayName"]!!.jsonPrimitive.content)
                assertEquals(java.time.Instant.ofEpochMilli(meal.timestamp).toString(), payload["interval"]!!.jsonObject["startTime"]!!.jsonPrimitive.content)
                assertEquals(150.0, payload["energy"]!!.jsonObject["kcal"]!!.jsonPrimitive.double, 0.0)
                assertEquals(12.0, payload["nutrients"]!!.jsonArray.single().jsonObject["quantity"]!!.jsonObject["grams"]!!.jsonPrimitive.double, 0.0)
                respond("""{"done":true,"response":{"name":"users/test-user/dataTypes/nutrition-log/dataPoints/99"}}""", HttpStatusCode.OK)

            }
        }) { install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) } }
        try {
            GoogleHealthLogService(GoogleHealthAuthRepositoryImpl(client, prefs, GoogleHealthTokenProvider { "synthetic-access" }), meals, mock(), gate)
                .logMealToGoogleHealthIfConnected(meal, false)
            assertEquals(listOf(HttpMethod.Post to "/v4/users/test-user/dataTypes/nutrition-log/dataPoints:batchDelete", HttpMethod.Post to "/v4/users/test-user/dataTypes/nutrition-log/dataPoints"), requests)
            assertEquals(meal.copy(googleHealthLogName = "users/test-user/dataTypes/nutrition-log/dataPoints/99"), meals.getMealById(7))
        } finally { client.close() }
    }

    @Test fun failedReplacementCreationSurvivesReopenAndRetryDoesNotDeleteAgain() = runTest {
        val name = "synthetic-fitbit-replacement"
        var disk = Room.databaseBuilder(context, AppDatabase::class.java, name).allowMainThreadQueries().build()
        val remote = mock<GoogleHealthAuthRepository>()
        whenever(remote.getAccessToken()).thenReturn("synthetic-access"); whenever(remote.observeLinked()).thenReturn(kotlinx.coroutines.flow.flowOf(true)); whenever(remote.observeUserId()).thenReturn(kotlinx.coroutines.flow.flowOf("test-user"))
        whenever(remote.deleteFoodLog("users/test-user/dataTypes/nutrition-log/dataPoints/88")).thenReturn(Result.success(Unit))
        whenever(remote.logFood(any())).thenReturn(Result.failure(IllegalStateException("synthetic offline")))
        try {
            var logger = RoomMealLoggerImpl(disk.loggedMealDao(), disk.savedMealDao(), mock(), gate)
            logger.logMeal(meal)
            GoogleHealthLogService(remote, logger, mock(), gate).logMealToGoogleHealthIfConnected(meal, false)
            val failed = logger.getMealById(7)!!
            assertNull(failed.googleHealthLogName)
            assertEquals(GoogleHealthLogService.FAILURE_MESSAGE, failed.fitbitSyncError)
            disk.close()
            disk = Room.databaseBuilder(context, AppDatabase::class.java, name).allowMainThreadQueries().build()
            logger = RoomMealLoggerImpl(disk.loggedMealDao(), disk.savedMealDao(), mock(), gate)
            // An editor opened before the confirmed deletion must not restore its stale ID.
            logger.updateMeal(meal.copy(foodName = "Three eggs"))
            assertNull(logger.getMealById(7)!!.googleHealthLogName)
            whenever(remote.logFood(any())).thenReturn(Result.success("users/test-user/dataTypes/nutrition-log/dataPoints/99"))
            GoogleHealthLogService(remote, logger, mock(), gate).logMealToGoogleHealthIfConnected(logger.getMealById(7)!!, false)
            assertEquals("users/test-user/dataTypes/nutrition-log/dataPoints/99", logger.getMealById(7)!!.googleHealthLogName)
            assertNull(logger.getMealById(7)!!.fitbitSyncError)
            verify(remote, times(1)).deleteFoodLog("users/test-user/dataTypes/nutrition-log/dataPoints/88")
            verify(remote, times(2)).logFood(any())
        } finally { disk.close(); context.deleteDatabase(name) }
    }

    @Test fun deniedApiPreservesTheSavedMealAndOldLinkWithoutCreatingOrShowingAutomaticErrors() = runTest {
        meals.logMeal(meal)
        val prefs = context.getSharedPreferences("synthetic-retired-fitbit", 0)
        prefs.edit().putString("google_account", "synthetic@example.test").putString("health_user_id", "test-user").commit()
        val requests = mutableListOf<HttpMethod>()
        val client = HttpClient(MockEngine { request ->
            requests += request.method
            assertEquals("/v4/users/test-user/dataTypes/nutrition-log/dataPoints:batchDelete", request.url.encodedPath)
            respond("""{"error":"gone"}""", HttpStatusCode.Forbidden, headersOf(HttpHeaders.ContentType, "application/json"))
        }) { install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) } }
        val feedback = mock<ActionFeedback>()
        try {
            GoogleHealthLogService(GoogleHealthAuthRepositoryImpl(client, prefs, GoogleHealthTokenProvider { "synthetic-access" }), meals, feedback, gate)
                .logMealToGoogleHealthIfConnected(meal, emitFailureFeedback = false)
            val failed = meals.getMealById(meal.id)!!
            assertEquals(meal, failed.copy(fitbitSyncError = null, fitbitSyncAttemptId = null))
            assertEquals("Google Health denied access. Check nutrition permissions and this app's access in your Google account.", failed.fitbitSyncError)
            assertFalse(failed.fitbitSyncAttemptId.isNullOrBlank())
            assertEquals(listOf(HttpMethod.Post), requests)
            verifyNoInteractions(feedback)
        } finally { client.close() }
    }

    @Test fun localDeletionWhileOldLogIsBeingRemovedNeverCreatesAReplacement() = runTest {
        meals.logMeal(meal)
        val remote = mock<GoogleHealthAuthRepository>()
        whenever(remote.getAccessToken()).thenReturn("synthetic-access"); whenever(remote.observeLinked()).thenReturn(kotlinx.coroutines.flow.flowOf(true)); whenever(remote.observeUserId()).thenReturn(kotlinx.coroutines.flow.flowOf("test-user"))
        val entered = CompletableDeferred<Unit>(); val release = CompletableDeferred<Unit>()
        doSuspendableAnswer { entered.complete(Unit); release.await(); Result.success(Unit) }
            .whenever(remote).deleteFoodLog("users/test-user/dataTypes/nutrition-log/dataPoints/88")
        val sync = launch { GoogleHealthLogService(remote, meals, mock(), gate).logMealToGoogleHealthIfConnected(meal, false) }
        entered.await()
        meals.deleteMealById(7)
        sync.cancel()
        release.complete(Unit); sync.join()
        assertNull(meals.getMealById(7))
        verify(remote, never()).logFood(any())
        assertEquals(0, db.loggedMealDao().fitbitDeletionAttempts("users/test-user/dataTypes/nutrition-log/dataPoints/88"))
    }
}
