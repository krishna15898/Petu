package com.example.petu.feature.nutrition.domain.service

import androidx.room.Room
import com.example.petu.core.backup.BackupStateGate
import com.example.petu.core.integrations.fitbit.FitbitAuthRepository
import com.example.petu.core.ui.feedback.ActionFeedback
import com.example.petu.feature.nutrition.data.db.AppDatabase
import com.example.petu.feature.nutrition.data.model.LoggedMeal
import com.example.petu.feature.nutrition.data.repository.RoomMealLoggerImpl
import com.example.petu.feature.nutrition.domain.model.NutrientDetail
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
class FitbitSyncRecoveryTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private fun open(name: String) = Room.databaseBuilder(context, AppDatabase::class.java, name)
        .allowMainThreadQueries().build()
    private fun logger(db: AppDatabase, gate: BackupStateGate) = RoomMealLoggerImpl(db.loggedMealDao(), db.savedMealDao(), mock(), gate)
    private fun meal() = LoggedMeal(7, "One egg", "meal.jpg", 1234,
        listOf(NutrientDetail("Calories", 75.0, "kcal")), fitbitLogId = 88)

    @Test fun failureSurvivesReopenAndExplicitRetrySyncsSavedMealWithoutAi() = runBlocking {
        val name = "owned-fitbit-recovery-${UUID.randomUUID()}"
        val gate = BackupStateGate(context)
        val remote = mock<FitbitAuthRepository>()
        whenever(remote.getAccessToken()).thenReturn("synthetic-token")
        whenever(remote.deleteFoodLog(eq(88))).thenReturn(Result.failure(IOException("synthetic rejection")))
        var db = open(name)
        try {
            var meals = logger(db, gate)
            meals.logMeal(meal())
            FitbitLogService(remote, meals, ActionFeedback(), gate).logMealToFitbitIfConnected(meal())
            val failed = meals.getMealById(7)!!
            assertEquals(meal(), failed.copy(fitbitSyncError = null, fitbitSyncAttemptId = null))
            assertEquals(FitbitLogService.FAILURE_MESSAGE, failed.fitbitSyncError)
            assertNotNull(failed.fitbitSyncAttemptId)
            db.close(); db = open(name); meals = logger(db, gate)
            val reopened = meals.getMealById(7)!!
            assertEquals(failed, reopened)
            val service = FitbitLogService(remote, meals, ActionFeedback(), gate)
            assertTrue(service.activeAttempts.value.isEmpty())
            verify(remote, times(1)).deleteFoodLog(eq(88))
            whenever(remote.deleteFoodLog(eq(88))).thenReturn(Result.success(Unit))
            whenever(remote.logFood(any())).thenReturn(Result.success(77L))
            service.logMealToFitbitIfConnected(reopened)
            assertEquals(meal().copy(fitbitLogId = 77), meals.getMealById(7))
            verify(remote, times(2)).deleteFoodLog(eq(88))
        } finally { db.close(); context.deleteDatabase(name) }
        Unit
    }

    @Test fun olderFailureCannotOverwriteANewerSuccessfulSync() = runBlocking {
        val name = "owned-fitbit-race-${UUID.randomUUID()}"; val db = open(name)
        try {
            val gate = BackupStateGate(context); val meals = logger(db, gate); meals.logMeal(meal())
            val remote = mock<FitbitAuthRepository>(); whenever(remote.getAccessToken()).thenReturn("synthetic-token")
            val entered = CompletableDeferred<Unit>(); val firstResult = CompletableDeferred<Result<Unit>>(); var calls = 0
            doSuspendableAnswer {
                if (++calls == 1) { entered.complete(Unit); firstResult.await() } else Result.success(Unit)
            }.whenever(remote).deleteFoodLog(eq(88))
            whenever(remote.logFood(any())).thenReturn(Result.success(77L))
            val service = FitbitLogService(remote, meals, ActionFeedback(), gate)
            val older = async(Dispatchers.IO) { service.logMealToFitbitIfConnected(meal()) }
            entered.await()
            // A separate service models a stale response crossing a process boundary.
            FitbitLogService(remote, meals, ActionFeedback(), gate)
                .logMealToFitbitIfConnected(meals.getMealById(7)!!)
            assertNull(meals.getMealById(7)!!.fitbitSyncError)
            firstResult.complete(Result.failure(IOException("older rejection"))); older.await()
            assertEquals(meal().copy(fitbitLogId = 77), meals.getMealById(7))
        } finally { db.close(); context.deleteDatabase(name) }
        Unit
    }

    @Test fun doubleRetryAdmitsOnlyOneUploadBeforeTheUiDisablesItsButton() = runBlocking {
        val name = "owned-fitbit-double-tap-${UUID.randomUUID()}"; val db = open(name)
        try {
            val gate = BackupStateGate(context); val meals = logger(db, gate)
            val unlinked = meal().copy(fitbitLogId = null, fitbitSyncError = FitbitLogService.FAILURE_MESSAGE,
                fitbitSyncAttemptId = "failed-attempt")
            meals.logMeal(unlinked)
            val remote = mock<FitbitAuthRepository>()
            whenever(remote.getAccessToken()).thenReturn("synthetic-token")
            val entered = CompletableDeferred<Unit>(); val release = CompletableDeferred<Unit>()
            doSuspendableAnswer { entered.complete(Unit); release.await(); Result.success(77L) }
                .whenever(remote).logFood(any())
            val service = FitbitLogService(remote, meals, ActionFeedback(), gate)
            val first = async(Dispatchers.IO) { service.logMealToFitbitIfConnected(unlinked) }
            entered.await()
            try {
                // Cover both a pre-write snapshot and the row visible before the
                // UI has collected its RUNNING/disabled state.
                for (snapshot in listOf(unlinked, meals.getMealById(7)!!)) {
                    val second = async(Dispatchers.IO) { service.logMealToFitbitIfConnected(snapshot) }
                    withTimeout(5000) { second.await() }
                    verify(remote, times(1)).logFood(any())
                    assertEquals(1, service.activeAttempts.value.size)
                }
            } finally {
                release.complete(Unit); first.await()
            }
            assertEquals(77L, meals.getMealById(7)!!.fitbitLogId)
            assertNull(meals.getMealById(7)!!.fitbitSyncError)
            assertTrue(service.activeAttempts.value.isEmpty())
            assertNull(db.loggedMealDao().fitbitDeletionAttempts(77L))
            verify(remote, times(1)).logFood(any())
        } finally { db.close(); context.deleteDatabase(name) }
        Unit
    }

    @Test fun newerUnlinkedEditWaitsAndReplacesTheIdReturnedByTheOlderUpload() = queuedEdit(null)
    @Test fun rejectedNewerLinkedEditRetainsItsOwnRetryAfterAnOlderFailure() = queuedEdit(88L, failLatest = true)
    @Test fun cancelledQueuedEditKeepsItsRetryUntilAnExplicitAttempt() = queuedEdit(88L, cancelQueued = true)

    private fun queuedEdit(existingId: Long?, failLatest: Boolean = false, cancelQueued: Boolean = false): Unit = runBlocking {
        val name = "owned-fitbit-queued-${UUID.randomUUID()}"; val db = open(name)
        try {
            val gate = BackupStateGate(context); val meals = logger(db, gate)
            val original = meal().copy(fitbitLogId = existingId); meals.logMeal(original)
            val remote = mock<FitbitAuthRepository>()
            whenever(remote.getAccessToken()).thenReturn("synthetic-token")
            val entered = CompletableDeferred<Unit>(); val release = CompletableDeferred<Unit>()
            doSuspendableAnswer {
                if (existingId == null && !entered.isCompleted) { entered.complete(Unit); release.await() }
                if (failLatest) Result.failure<Long>(IOException("newer rejection")) else Result.success(77L)
            }.whenever(remote).logFood(any())
            doSuspendableAnswer {
                if (existingId != null && !entered.isCompleted) {
                    entered.complete(Unit); release.await(); Result.failure<Unit>(IOException("older rejection"))
                } else Result.success(Unit)
            }.whenever(remote).deleteFoodLog(any())
            val service = FitbitLogService(remote, meals, ActionFeedback(), gate)
            val first = async(Dispatchers.IO) { service.logMealToFitbitIfConnected(original) }
            entered.await()
            // Match a manual save that constructs a fresh LoggedMeal, clearing the
            // old attempt fields while the earlier HTTP request is still running.
            val newer = original.copy(foodName = "Two eggs", timestamp = 5678,
                nutrients = listOf(NutrientDetail("Calories", 150.0, "kcal")),
                fitbitSyncError = null, fitbitSyncAttemptId = null)
            meals.updateMeal(newer)
            val second = async(Dispatchers.IO) { service.logMealToFitbitIfConnected(newer) }
            var queued: LoggedMeal? = null
            try {
                withTimeout(5000) { service.activeAttempts.first { it.size == 2 } }
                queued = meals.getMealById(7)!!
                assertEquals(newer, queued.copy(fitbitSyncError = null, fitbitSyncAttemptId = null))
                assertEquals(FitbitLogService.PENDING_MESSAGE, queued.fitbitSyncError)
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
                assertEquals(FitbitLogService.PENDING_MESSAGE, retained.fitbitSyncError)
                assertTrue(service.activeAttempts.value.isEmpty())
                verify(remote, times(1)).deleteFoodLog(any())
                service.logMealToFitbitIfConnected(retained)
            }
            val saved = meals.getMealById(7)!!
            assertEquals(newer.copy(fitbitLogId = if (failLatest) null else 77L),
                saved.copy(fitbitSyncError = null, fitbitSyncAttemptId = null))
            if (failLatest) {
                assertEquals(FitbitLogService.FAILURE_MESSAGE, saved.fitbitSyncError)
                assertEquals(queued!!.fitbitSyncAttemptId, saved.fitbitSyncAttemptId)
            } else { assertNull(saved.fitbitSyncError); assertNull(saved.fitbitSyncAttemptId) }
            verify(remote, times(if (existingId == null) 2 else 1)).logFood(any())
            verify(remote, times(if (existingId == null) 1 else 2)).deleteFoodLog(any())
            val payload = argumentCaptor<com.example.petu.core.integrations.fitbit.FitbitFoodLogEntry>()
            verify(remote, atLeastOnce()).logFood(payload.capture())
            assertEquals("Two eggs", payload.lastValue.foodName)
            assertEquals(5678L, payload.lastValue.timestampMillis)
            assertEquals(150.0, payload.lastValue.nutrients["Calories"]!!, 0.0)
            assertNull(db.loggedMealDao().fitbitDeletionAttempts(existingId ?: 77L))
        } finally { db.close(); context.deleteDatabase(name) }
        Unit
    }

    @Test fun interruptedSyncKeepsAnExplicitRetryHandle() = runBlocking {
        val name = "owned-fitbit-interrupt-${UUID.randomUUID()}"; val db = open(name)
        try {
            val gate = BackupStateGate(context); val meals = logger(db, gate); meals.logMeal(meal())
            val remote = mock<FitbitAuthRepository>(); whenever(remote.getAccessToken()).thenReturn("synthetic-token")
            whenever(remote.deleteFoodLog(eq(88))).thenThrow(CancellationException("synthetic cancellation"))
            val service = FitbitLogService(remote, meals, ActionFeedback(), gate)
            assertTrue(runCatching { service.logMealToFitbitIfConnected(meal()) }.exceptionOrNull() is CancellationException)
            assertEquals(FitbitLogService.PENDING_MESSAGE, meals.getMealById(7)!!.fitbitSyncError)
            assertTrue(service.activeAttempts.value.isEmpty())
            verify(remote, times(1)).deleteFoodLog(eq(88))
        } finally { db.close(); context.deleteDatabase(name) }
        Unit
    }
}
