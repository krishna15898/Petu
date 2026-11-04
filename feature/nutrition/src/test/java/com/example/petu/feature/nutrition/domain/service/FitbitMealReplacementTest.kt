package com.example.petu.feature.nutrition.domain.service

import androidx.room.Room
import com.example.petu.core.backup.BackupStateGate
import com.example.petu.core.integrations.fitbit.FitbitAuthRepository
import com.example.petu.core.integrations.fitbit.FitbitAuthRepositoryImpl
import com.example.petu.core.integrations.fitbit.FitbitServiceRetiredException
import com.example.petu.core.ui.feedback.ActionFeedback
import com.example.petu.feature.nutrition.data.db.AppDatabase
import com.example.petu.feature.nutrition.data.model.LoggedMeal
import com.example.petu.feature.nutrition.data.repository.RoomMealLoggerImpl
import com.example.petu.feature.nutrition.domain.model.NutrientDetail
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
class FitbitMealReplacementTest {
    private val context = RuntimeEnvironment.getApplication()
    private val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
        .allowMainThreadQueries().setQueryExecutor(Executor { it.run() })
        .setTransactionExecutor(Executor { it.run() }).build()
    private val gate = BackupStateGate(context)
    private val meals = RoomMealLoggerImpl(db.loggedMealDao(), db.savedMealDao(), mock(), gate)
    private val meal = LoggedMeal(7, "Two eggs", null, 1_760_486_400_000,
        listOf(NutrientDetail("Calories", 150.0, "kcal"), NutrientDetail("Protein", 12.0, "g")), fitbitLogId = 88)
    @After fun close() = db.close()

    @Test fun fullEditDeletesOldLogThenCreatesCurrentNameDateAndMacros() = runTest {
        meals.logMeal(meal)
        val prefs = context.getSharedPreferences("synthetic-fitbit", 0)
        prefs.edit().putString("fitbit_access_token", "synthetic-access")
            .putLong("fitbit_expires_at", System.currentTimeMillis() + 600_000).commit()
        val requests = mutableListOf<Pair<HttpMethod, String>>()
        val client = HttpClient(MockEngine { request ->
            requests += request.method to request.url.encodedPath
            assertEquals("Bearer synthetic-access", request.headers[HttpHeaders.Authorization])
            if (request.method == HttpMethod.Delete) {
                assertEquals(88L, meals.getMealById(7)!!.fitbitLogId)
                respond("", HttpStatusCode.NoContent)
            } else {
                assertNull(meals.getMealById(7)!!.fitbitLogId)
                assertEquals("/1/user/-/foods/log.json", request.url.encodedPath)
                val form = parseQueryString((request.body as OutgoingContent.ByteArrayContent).bytes().decodeToString())
                assertEquals("Two eggs", form["foodName"])
                assertEquals(java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date(meal.timestamp)), form["date"])
                assertEquals("150", form["calories"])
                assertEquals("12", form["protein"])
                respond("""{"foodLog":{"logId":99}}""", HttpStatusCode.Created,
                    headersOf(HttpHeaders.ContentType, "application/json"))
            }
        }) { install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) } }
        try {
            FitbitLogService(FitbitAuthRepositoryImpl(client, prefs), meals, mock(), gate)
                .logMealToFitbitIfConnected(meal, false)
            assertEquals(listOf(HttpMethod.Delete to "/1/user/-/foods/log/88.json", HttpMethod.Post to "/1/user/-/foods/log.json"), requests)
            assertEquals(meal.copy(fitbitLogId = 99), meals.getMealById(7))
        } finally { client.close() }
    }

    @Test fun failedReplacementCreationSurvivesReopenAndRetryDoesNotDeleteAgain() = runTest {
        val name = "synthetic-fitbit-replacement"
        var disk = Room.databaseBuilder(context, AppDatabase::class.java, name).allowMainThreadQueries().build()
        val remote = mock<FitbitAuthRepository>()
        whenever(remote.getAccessToken()).thenReturn("synthetic-access")
        whenever(remote.deleteFoodLog(88)).thenReturn(Result.success(Unit))
        whenever(remote.logFood(any())).thenReturn(Result.failure(IllegalStateException("synthetic offline")))
        try {
            var logger = RoomMealLoggerImpl(disk.loggedMealDao(), disk.savedMealDao(), mock(), gate)
            logger.logMeal(meal)
            FitbitLogService(remote, logger, mock(), gate).logMealToFitbitIfConnected(meal, false)
            val failed = logger.getMealById(7)!!
            assertNull(failed.fitbitLogId)
            assertEquals(FitbitLogService.FAILURE_MESSAGE, failed.fitbitSyncError)
            disk.close()
            disk = Room.databaseBuilder(context, AppDatabase::class.java, name).allowMainThreadQueries().build()
            logger = RoomMealLoggerImpl(disk.loggedMealDao(), disk.savedMealDao(), mock(), gate)
            // An editor opened before the confirmed deletion must not restore its stale ID.
            logger.updateMeal(meal.copy(foodName = "Three eggs"))
            assertNull(logger.getMealById(7)!!.fitbitLogId)
            whenever(remote.logFood(any())).thenReturn(Result.success(99L))
            FitbitLogService(remote, logger, mock(), gate).logMealToFitbitIfConnected(logger.getMealById(7)!!, false)
            assertEquals(99L, logger.getMealById(7)!!.fitbitLogId)
            assertNull(logger.getMealById(7)!!.fitbitSyncError)
            verify(remote, times(1)).deleteFoodLog(88)
            verify(remote, times(2)).logFood(any())
        } finally { disk.close(); context.deleteDatabase(name) }
    }

    @Test fun retiredApiPreservesTheSavedMealAndOldLinkWithoutCreatingOrShowingAutomaticErrors() = runTest {
        meals.logMeal(meal)
        val prefs = context.getSharedPreferences("synthetic-retired-fitbit", 0)
        prefs.edit().putString("fitbit_access_token", "synthetic-access")
            .putLong("fitbit_expires_at", System.currentTimeMillis() + 600_000).commit()
        val requests = mutableListOf<HttpMethod>()
        val client = HttpClient(MockEngine { request ->
            requests += request.method
            assertEquals("/1/user/-/foods/log/88.json", request.url.encodedPath)
            respond("""{"error":"gone"}""", HttpStatusCode.Gone, headersOf(HttpHeaders.ContentType, "application/json"))
        }) { install(ContentNegotiation) { json(Json { ignoreUnknownKeys = true }) } }
        val feedback = mock<ActionFeedback>()
        try {
            FitbitLogService(FitbitAuthRepositoryImpl(client, prefs), meals, feedback, gate)
                .logMealToFitbitIfConnected(meal, emitFailureFeedback = false)
            val failed = meals.getMealById(meal.id)!!
            assertEquals(meal, failed.copy(fitbitSyncError = null, fitbitSyncAttemptId = null))
            assertEquals(FitbitServiceRetiredException().message, failed.fitbitSyncError)
            assertFalse(failed.fitbitSyncAttemptId.isNullOrBlank())
            assertEquals(listOf(HttpMethod.Delete), requests)
            verifyNoInteractions(feedback)
        } finally { client.close() }
    }

    @Test fun localDeletionWhileOldLogIsBeingRemovedNeverCreatesAReplacement() = runTest {
        meals.logMeal(meal)
        val remote = mock<FitbitAuthRepository>()
        whenever(remote.getAccessToken()).thenReturn("synthetic-access")
        val entered = CompletableDeferred<Unit>(); val release = CompletableDeferred<Unit>()
        doSuspendableAnswer { entered.complete(Unit); release.await(); Result.success(Unit) }
            .whenever(remote).deleteFoodLog(88)
        val sync = launch { FitbitLogService(remote, meals, mock(), gate).logMealToFitbitIfConnected(meal, false) }
        entered.await()
        meals.deleteMealById(7)
        sync.cancel()
        release.complete(Unit); sync.join()
        assertNull(meals.getMealById(7))
        verify(remote, never()).logFood(any())
        assertEquals(0, db.loggedMealDao().fitbitDeletionAttempts(88))
    }
}
