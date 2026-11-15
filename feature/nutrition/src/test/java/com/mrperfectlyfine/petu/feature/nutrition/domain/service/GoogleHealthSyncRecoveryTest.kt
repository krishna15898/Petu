package com.mrperfectlyfine.petu.feature.nutrition.domain.service

import androidx.room.Room
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.integrations.googlehealth.GoogleHealthAuthRepository
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import com.mrperfectlyfine.petu.feature.nutrition.data.db.AppDatabase
import com.mrperfectlyfine.petu.feature.nutrition.data.model.LoggedMeal
import com.mrperfectlyfine.petu.feature.nutrition.data.repository.RoomMealLoggerImpl
import com.mrperfectlyfine.petu.feature.nutrition.domain.model.NutrientDetail
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class GoogleHealthSyncRecoveryTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private fun open(name: String) = Room.databaseBuilder(context, AppDatabase::class.java, name)
        .allowMainThreadQueries().build()
    private fun logger(db: AppDatabase, gate: BackupStateGate) = RoomMealLoggerImpl(db.loggedMealDao(), db.savedMealDao(), mock(), gate)
    private fun meal() = LoggedMeal(7, "One egg", "meal.jpg", 1234,
        listOf(NutrientDetail("Calories", 75.0, "kcal")), googleHealthLogName = "users/test-user/dataTypes/nutrition-log/dataPoints/88")

    @Test fun failureSurvivesReopenAndExplicitRetrySyncsSavedMealWithoutAi() = runBlocking {
        val name = "owned-fitbit-recovery-${UUID.randomUUID()}"
        val gate = BackupStateGate(context)
        val remote = mock<GoogleHealthAuthRepository>()
        whenever(remote.getAccessToken()).thenReturn("synthetic-token"); whenever(remote.observeLinked()).thenReturn(kotlinx.coroutines.flow.flowOf(true)); whenever(remote.observeUserId()).thenReturn(kotlinx.coroutines.flow.flowOf("test-user"))
        whenever(remote.deleteFoodLog(eq("users/test-user/dataTypes/nutrition-log/dataPoints/88"))).thenReturn(Result.failure(IOException("synthetic rejection")))
        var db = open(name)
        try {
            var meals = logger(db, gate)
            meals.logMeal(meal())
            GoogleHealthLogService(remote, meals, ActionFeedback(), gate).logMealToGoogleHealthIfConnected(meal())
            val failed = meals.getMealById(7)!!
            assertEquals(meal(), failed.copy(fitbitSyncError = null, fitbitSyncAttemptId = null))
            assertEquals(GoogleHealthLogService.FAILURE_MESSAGE, failed.fitbitSyncError)
            assertNotNull(failed.fitbitSyncAttemptId)
            db.close(); db = open(name); meals = logger(db, gate)
            val reopened = meals.getMealById(7)!!
            assertEquals(failed, reopened)
            val service = GoogleHealthLogService(remote, meals, ActionFeedback(), gate)
            assertTrue(service.activeAttempts.value.isEmpty())
            verify(remote, times(1)).deleteFoodLog(eq("users/test-user/dataTypes/nutrition-log/dataPoints/88"))
            whenever(remote.deleteFoodLog(eq("users/test-user/dataTypes/nutrition-log/dataPoints/88"))).thenReturn(Result.success(Unit))
            whenever(remote.logFood(any())).thenReturn(Result.success("users/test-user/dataTypes/nutrition-log/dataPoints/77"))
            service.logMealToGoogleHealthIfConnected(reopened)
            assertEquals(meal().copy(googleHealthLogName = "users/test-user/dataTypes/nutrition-log/dataPoints/77"), meals.getMealById(7))
            verify(remote, times(2)).deleteFoodLog(eq("users/test-user/dataTypes/nutrition-log/dataPoints/88"))
        } finally { db.close(); context.deleteDatabase(name) }
        Unit
    }

    @Test fun olderFailureCannotOverwriteANewerSuccessfulSync() = runBlocking {
        val name = "owned-fitbit-race-${UUID.randomUUID()}"; val db = open(name)
        try {
            val gate = BackupStateGate(context); val meals = logger(db, gate); meals.logMeal(meal())
            val remote = mock<GoogleHealthAuthRepository>(); whenever(remote.getAccessToken()).thenReturn("synthetic-token"); whenever(remote.observeLinked()).thenReturn(kotlinx.coroutines.flow.flowOf(true)); whenever(remote.observeUserId()).thenReturn(kotlinx.coroutines.flow.flowOf("test-user"))
            val entered = CompletableDeferred<Unit>(); val firstResult = CompletableDeferred<Result<Unit>>(); var calls = 0
            doSuspendableAnswer {
                if (++calls == 1) { entered.complete(Unit); firstResult.await() } else Result.success(Unit)
            }.whenever(remote).deleteFoodLog(eq("users/test-user/dataTypes/nutrition-log/dataPoints/88"))
            whenever(remote.logFood(any())).thenReturn(Result.success("users/test-user/dataTypes/nutrition-log/dataPoints/77"))
            val service = GoogleHealthLogService(remote, meals, ActionFeedback(), gate)
            val older = async(Dispatchers.IO) { service.logMealToGoogleHealthIfConnected(meal()) }
            entered.await()
            // A separate service models a stale response crossing a process boundary.
            GoogleHealthLogService(remote, meals, ActionFeedback(), gate)
                .logMealToGoogleHealthIfConnected(meals.getMealById(7)!!)
            assertNull(meals.getMealById(7)!!.fitbitSyncError)
            firstResult.complete(Result.failure(IOException("older rejection"))); older.await()
            assertEquals(meal().copy(googleHealthLogName = "users/test-user/dataTypes/nutrition-log/dataPoints/77"), meals.getMealById(7))
        } finally { db.close(); context.deleteDatabase(name) }
        Unit
    }

    @Test fun doubleRetryAdmitsOnlyOneUploadBeforeTheUiDisablesItsButton() = runBlocking {
        val name = "owned-fitbit-double-tap-${UUID.randomUUID()}"; val db = open(name)
        try {
            val gate = BackupStateGate(context); val meals = logger(db, gate)
            val unlinked = meal().copy(googleHealthLogName = null, fitbitSyncError = GoogleHealthLogService.FAILURE_MESSAGE,
                fitbitSyncAttemptId = "failed-attempt")
            meals.logMeal(unlinked)
            val remote = mock<GoogleHealthAuthRepository>()
            whenever(remote.getAccessToken()).thenReturn("synthetic-token"); whenever(remote.observeLinked()).thenReturn(kotlinx.coroutines.flow.flowOf(true)); whenever(remote.observeUserId()).thenReturn(kotlinx.coroutines.flow.flowOf("test-user"))
            val entered = CompletableDeferred<Unit>(); val release = CompletableDeferred<Unit>()
            doSuspendableAnswer { entered.complete(Unit); release.await(); Result.success("users/test-user/dataTypes/nutrition-log/dataPoints/77") }
                .whenever(remote).logFood(any())
            val service = GoogleHealthLogService(remote, meals, ActionFeedback(), gate)
            val first = async(Dispatchers.IO) { service.logMealToGoogleHealthIfConnected(unlinked) }
            entered.await()
            try {
                // Cover both a pre-write snapshot and the row visible before the
                // UI has collected its RUNNING/disabled state.
                for (snapshot in listOf(unlinked, meals.getMealById(7)!!)) {
                    val second = async(Dispatchers.IO) { service.logMealToGoogleHealthIfConnected(snapshot) }
                    withTimeout(5000) { second.await() }
                    verify(remote, times(1)).logFood(any())
                    assertEquals(1, service.activeAttempts.value.size)
                }
            } finally {
                release.complete(Unit); first.await()
            }
            assertEquals("users/test-user/dataTypes/nutrition-log/dataPoints/77", meals.getMealById(7)!!.googleHealthLogName)
            assertNull(meals.getMealById(7)!!.fitbitSyncError)
            assertTrue(service.activeAttempts.value.isEmpty())
            assertNull(db.loggedMealDao().fitbitDeletionAttempts("users/test-user/dataTypes/nutrition-log/dataPoints/77"))
            verify(remote, times(1)).logFood(any())
        } finally { db.close(); context.deleteDatabase(name) }
        Unit
    }

    @Test fun newerUnlinkedEditWaitsAndReplacesTheIdReturnedByTheOlderUpload() = queuedEdit(null)
    @Test fun rejectedNewerLinkedEditRetainsItsOwnRetryAfterAnOlderFailure() = queuedEdit("users/test-user/dataTypes/nutrition-log/dataPoints/88", failLatest = true)
    @Test fun cancelledQueuedEditKeepsItsRetryUntilAnExplicitAttempt() = queuedEdit("users/test-user/dataTypes/nutrition-log/dataPoints/88", cancelQueued = true)

    private fun queuedEdit(existingId: String?, failLatest: Boolean = false, cancelQueued: Boolean = false): Unit = runBlocking {
        val name = "owned-fitbit-queued-${UUID.randomUUID()}"; val db = open(name)
        try {
            val gate = BackupStateGate(context); val meals = logger(db, gate)
            val original = meal().copy(googleHealthLogName = existingId); meals.logMeal(original)
            val remote = mock<GoogleHealthAuthRepository>()
            whenever(remote.getAccessToken()).thenReturn("synthetic-token"); whenever(remote.observeLinked()).thenReturn(kotlinx.coroutines.flow.flowOf(true)); whenever(remote.observeUserId()).thenReturn(kotlinx.coroutines.flow.flowOf("test-user"))
            val entered = CompletableDeferred<Unit>(); val release = CompletableDeferred<Unit>()
            doSuspendableAnswer {
                if (existingId == null && !entered.isCompleted) { entered.complete(Unit); release.await() }
                if (failLatest) Result.failure<String>(IOException("newer rejection")) else Result.success("users/test-user/dataTypes/nutrition-log/dataPoints/77")
            }.whenever(remote).logFood(any())
            doSuspendableAnswer {
                if (existingId != null && !entered.isCompleted) {
                    entered.complete(Unit); release.await(); Result.failure<Unit>(IOException("older rejection"))
                } else Result.success(Unit)
            }.whenever(remote).deleteFoodLog(any())
            val service = GoogleHealthLogService(remote, meals, ActionFeedback(), gate)
            val first = async(Dispatchers.IO) { service.logMealToGoogleHealthIfConnected(original) }
            entered.await()
            // Match a manual save that constructs a fresh LoggedMeal, clearing the
            // old attempt fields while the earlier HTTP request is still running.
            val newer = original.copy(foodName = "Two eggs", timestamp = 5678,
                nutrients = listOf(NutrientDetail("Calories", 150.0, "kcal")),
                fitbitSyncError = null, fitbitSyncAttemptId = null)
            meals.updateMeal(newer)
            val second = async(Dispatchers.IO) { service.logMealToGoogleHealthIfConnected(newer) }
            var queued: LoggedMeal? = null
            try {
                withTimeout(5000) { service.activeAttempts.first { it.size == 2 } }
                queued = meals.getMealById(7)!!
                assertEquals(newer, queued.copy(fitbitSyncError = null, fitbitSyncAttemptId = null, googleHealthWriteState = null))
                assertEquals(GoogleHealthLogService.PENDING_MESSAGE, queued.fitbitSyncError)
                assertNotNull(queued.fitbitSyncAttemptId)
                verify(remote, times(if (existingId == null) 1 else 0)).logFood(any())
                verify(remote, times(if (existingId == null) 0 else 1)).deleteFoodLog(any())
                if (cancelQueued) second.cancelAndJoin()
            } finally {
                release.complete(Unit); first.await()
                if (!second.isCancelled) second.await()
            }
            if (cancelQueued) {
                val retained = meals.getMealById(7)!!
                assertEquals(queued!!.fitbitSyncAttemptId, retained.fitbitSyncAttemptId)
                assertEquals(GoogleHealthLogService.PENDING_MESSAGE, retained.fitbitSyncError)
                assertTrue(service.activeAttempts.value.isEmpty())
                verify(remote, times(1)).deleteFoodLog(any())
                service.logMealToGoogleHealthIfConnected(retained)
            }
            val saved = meals.getMealById(7)!!
            assertEquals(newer.copy(googleHealthLogName = if (failLatest) null else "users/test-user/dataTypes/nutrition-log/dataPoints/77"),
                saved.copy(fitbitSyncError = null, fitbitSyncAttemptId = null))
            if (failLatest) {
                assertEquals(GoogleHealthLogService.FAILURE_MESSAGE, saved.fitbitSyncError)
                assertEquals(queued!!.fitbitSyncAttemptId, saved.fitbitSyncAttemptId)
            } else { assertNull(saved.fitbitSyncError); assertNull(saved.fitbitSyncAttemptId) }
            verify(remote, times(if (existingId == null) 2 else 1)).logFood(any())
            verify(remote, times(if (existingId == null) 1 else 2)).deleteFoodLog(any())
            val payload = argumentCaptor<com.mrperfectlyfine.petu.core.integrations.googlehealth.GoogleHealthFoodLogEntry>()
            verify(remote, atLeastOnce()).logFood(payload.capture())
            assertEquals("Two eggs", payload.lastValue.foodName)
            assertEquals(5678L, payload.lastValue.timestampMillis)
            assertEquals(150.0, payload.lastValue.nutrients.single { it.name == "Calories" }.amount, 0.0)
            assertNull(db.loggedMealDao().fitbitDeletionAttempts(existingId ?: "users/test-user/dataTypes/nutrition-log/dataPoints/77"))
        } finally { db.close(); context.deleteDatabase(name) }
        Unit
    }

    @Test fun interruptedSyncKeepsAnExplicitRetryHandle() = runBlocking {
        val name = "owned-fitbit-interrupt-${UUID.randomUUID()}"; val db = open(name)
        try {
            val gate = BackupStateGate(context); val meals = logger(db, gate); meals.logMeal(meal())
            val remote = mock<GoogleHealthAuthRepository>(); whenever(remote.getAccessToken()).thenReturn("synthetic-token"); whenever(remote.observeLinked()).thenReturn(kotlinx.coroutines.flow.flowOf(true)); whenever(remote.observeUserId()).thenReturn(kotlinx.coroutines.flow.flowOf("test-user"))
            whenever(remote.deleteFoodLog(eq("users/test-user/dataTypes/nutrition-log/dataPoints/88"))).thenThrow(CancellationException("synthetic cancellation"))
            val service = GoogleHealthLogService(remote, meals, ActionFeedback(), gate)
            assertTrue(runCatching { service.logMealToGoogleHealthIfConnected(meal()) }.exceptionOrNull() is CancellationException)
            assertEquals(GoogleHealthLogService.PENDING_MESSAGE, meals.getMealById(7)!!.fitbitSyncError)
            assertTrue(service.activeAttempts.value.isEmpty())
            verify(remote, times(1)).deleteFoodLog(eq("users/test-user/dataTypes/nutrition-log/dataPoints/88"))
        } finally { db.close(); context.deleteDatabase(name) }
        Unit
    }
}
