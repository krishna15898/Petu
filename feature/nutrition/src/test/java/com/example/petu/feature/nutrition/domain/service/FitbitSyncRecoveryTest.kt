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
        whenever(remote.updateFoodLog(eq(88), any())).thenReturn(Result.failure(IOException("synthetic rejection")))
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
            verify(remote, times(1)).updateFoodLog(eq(88), any())
            whenever(remote.updateFoodLog(eq(88), any())).thenReturn(Result.success(Unit))
            service.logMealToFitbitIfConnected(reopened)
            assertEquals(meal(), meals.getMealById(7))
            verify(remote, times(2)).updateFoodLog(eq(88), any())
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
            }.whenever(remote).updateFoodLog(eq(88), any())
            val service = FitbitLogService(remote, meals, ActionFeedback(), gate)
            val older = async(Dispatchers.IO) { service.logMealToFitbitIfConnected(meal()) }
            entered.await()
            // A separate service models a stale response crossing a process boundary.
            FitbitLogService(remote, meals, ActionFeedback(), gate)
                .logMealToFitbitIfConnected(meals.getMealById(7)!!)
            assertNull(meals.getMealById(7)!!.fitbitSyncError)
            firstResult.complete(Result.failure(IOException("older rejection"))); older.await()
            assertEquals(meal(), meals.getMealById(7))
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
            val second = async(Dispatchers.IO) { service.logMealToFitbitIfConnected(unlinked) }
            try {
                withTimeout(5000) { second.await() }
                verify(remote, times(1)).logFood(any())
                assertEquals(1, service.activeAttempts.value.size)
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

    @Test fun interruptedSyncKeepsAnExplicitRetryHandle() = runBlocking {
        val name = "owned-fitbit-interrupt-${UUID.randomUUID()}"; val db = open(name)
        try {
            val gate = BackupStateGate(context); val meals = logger(db, gate); meals.logMeal(meal())
            val remote = mock<FitbitAuthRepository>(); whenever(remote.getAccessToken()).thenReturn("synthetic-token")
            whenever(remote.updateFoodLog(eq(88), any())).thenThrow(CancellationException("synthetic cancellation"))
            val service = FitbitLogService(remote, meals, ActionFeedback(), gate)
            assertTrue(runCatching { service.logMealToFitbitIfConnected(meal()) }.exceptionOrNull() is CancellationException)
            assertEquals(FitbitLogService.PENDING_MESSAGE, meals.getMealById(7)!!.fitbitSyncError)
            assertTrue(service.activeAttempts.value.isEmpty())
            verify(remote, times(1)).updateFoodLog(eq(88), any())
        } finally { db.close(); context.deleteDatabase(name) }
        Unit
    }
}
