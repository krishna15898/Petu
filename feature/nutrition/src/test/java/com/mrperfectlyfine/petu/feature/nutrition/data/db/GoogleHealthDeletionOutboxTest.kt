package com.mrperfectlyfine.petu.feature.nutrition.data.db

import androidx.room.Room
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequest
import androidx.work.impl.WorkManagerImpl
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import com.mrperfectlyfine.petu.feature.nutrition.data.model.LoggedMeal
import com.mrperfectlyfine.petu.feature.nutrition.data.repository.RoomMealLoggerImpl
import com.mrperfectlyfine.petu.feature.nutrition.domain.async.GoogleHealthMealDeletionScheduler
import java.util.UUID
import java.util.concurrent.Executor
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mockStatic
import org.mockito.kotlin.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class GoogleHealthDeletionOutboxTest {
    @Test fun disabledReleaseRetainsOutboxWithoutObservingOrSchedulingIt() = runTest {
        val id = linked(); meals().deleteMealById(id)
        val startup = mock<LoggedMealDao>()
        val feedback = mock<ActionFeedback>()
        val scheduler = GoogleHealthMealDeletionScheduler(context, feedback, startup,
            StandardTestDispatcher(testScheduler),
            com.mrperfectlyfine.petu.core.integrations.googlehealth.DisabledGoogleHealthAuthRepository())
        scheduler.resumePending()
        scheduler.enqueue("users/test-user/dataTypes/nutrition-log/dataPoints/77")
        advanceUntilIdle()
        verifyNoInteractions(startup, feedback)
        assertEquals(0, dao.fitbitDeletionAttempts("users/test-user/dataTypes/nutrition-log/dataPoints/77"))
        assertEquals(1, dao.pendingGoogleHealthDeletions().first().size)
    }
    private val context = RuntimeEnvironment.getApplication()
    private val name = "outbox-${UUID.randomUUID()}"
    private fun open() = Room.databaseBuilder(context, AppDatabase::class.java, name)
        .allowMainThreadQueries().setQueryExecutor(Executor { it.run() })
        .setTransactionExecutor(Executor { it.run() }).build()
    private var db = open()
    private val dao get() = db.loggedMealDao()
    private fun meals() = RoomMealLoggerImpl(dao, db.savedMealDao(), mock(), BackupStateGate(context))
    private suspend fun linked() = dao.insertLoggedMeal(LoggedMeal(foodName = "Synthetic meal",
        imageFileName = null, timestamp = 0, nutrients = emptyList(), googleHealthLogName = "users/test-user/dataTypes/nutrition-log/dataPoints/77"))

    @After fun close() { db.close(); context.deleteDatabase(name) }

    @Test fun commitSurvivesProcessGapBeforeAnySchedulerRuns() = runBlocking {
        val id = linked()
        meals().deleteMealById(id)
        db.close(); db = open()
        assertNull(dao.getLoggedMealByIdOnce(id))
        assertEquals(0, dao.fitbitDeletionAttempts("users/test-user/dataTypes/nutrition-log/dataPoints/77"))
        assertEquals(listOf("users/test-user/dataTypes/nutrition-log/dataPoints/77"), dao.pendingGoogleHealthDeletions().first())
    }

    @Test fun failedLocalDeleteRollsBackBothRowAndOutbox() = runBlocking {
        val id = linked()
        db.openHelper.writableDatabase.execSQL("CREATE TRIGGER synthetic_fail BEFORE DELETE ON logged_meals BEGIN SELECT RAISE(ABORT, 'synthetic disk failure'); END")
        try { meals().deleteMealById(id); fail("Expected rollback") } catch (_: android.database.sqlite.SQLiteException) { }
        assertNotNull(dao.getLoggedMealByIdOnce(id))
        assertNull(dao.fitbitDeletionAttempts("users/test-user/dataTypes/nutrition-log/dataPoints/77"))
    }

    @Test fun retryClaimsSurviveReopenAndRepeatedLocalReferencesNeverResetBudget() = runBlocking {
        meals().deleteMealById(linked())
        repeat(2) { assertEquals(1, dao.claimGoogleHealthDeletionAttempt("users/test-user/dataTypes/nutrition-log/dataPoints/77")) }
        meals().deleteMealById(linked())
        db.close(); db = open()
        assertEquals(2, dao.fitbitDeletionAttempts("users/test-user/dataTypes/nutrition-log/dataPoints/77"))
        repeat(2) { assertEquals(1, dao.claimGoogleHealthDeletionAttempt("users/test-user/dataTypes/nutrition-log/dataPoints/77")) }
        assertEquals(0, dao.claimGoogleHealthDeletionAttempt("users/test-user/dataTypes/nutrition-log/dataPoints/77"))
        assertEquals(4, dao.fitbitDeletionAttempts("users/test-user/dataTypes/nutrition-log/dataPoints/77"))
    }

    @Test fun unlinkedDeletionDoesNotCreateCleanupIntent() = runBlocking {
        val id = dao.insertLoggedMeal(LoggedMeal(foodName = "Local meal", imageFileName = null,
            timestamp = 0, nutrients = emptyList()))
        meals().deleteMealById(id)
        assertNull(dao.getLoggedMealByIdOnce(id))
        assertTrue(dao.pendingGoogleHealthDeletions().first().isEmpty())
    }

    @Test fun enqueueRejectionRetainsIntentAndStartupSchedulesItsRealDatabaseId() = runTest {
        val id = linked(); meals().deleteMealById(id)
        val feedback = mock<ActionFeedback>()
        // Bound the actual Room observation to one startup snapshot for this process fixture.
        val startup = mock<LoggedMealDao>()
        whenever(startup.pendingGoogleHealthDeletions()).thenReturn(dao.pendingGoogleHealthDeletions().take(1))
        val scheduler = GoogleHealthMealDeletionScheduler(context, feedback, startup, StandardTestDispatcher(testScheduler), mock())
        val manager = mock<WorkManagerImpl>()
        mockStatic(WorkManagerImpl::class.java).use { work ->
            work.`when`<WorkManagerImpl> { WorkManagerImpl.getInstance(context) }.thenThrow(IllegalStateException("synthetic rejected enqueue"))
            scheduler.enqueue("users/test-user/dataTypes/nutrition-log/dataPoints/77")
            assertEquals(0, dao.fitbitDeletionAttempts("users/test-user/dataTypes/nutrition-log/dataPoints/77"))
            work.`when`<WorkManagerImpl> { WorkManagerImpl.getInstance(context) }.thenReturn(manager)
            scheduler.resumePending(); advanceUntilIdle()
            val request = argumentCaptor<OneTimeWorkRequest>()
            verify(manager).enqueueUniqueWork(eq("nutrition.google-health-delete.users/test-user/dataTypes/nutrition-log/dataPoints/77"), eq(ExistingWorkPolicy.KEEP), request.capture())
            assertEquals("users/test-user/dataTypes/nutrition-log/dataPoints/77", request.firstValue.workSpec.input.getString(GoogleHealthMealDeletionScheduler.KEY_LOG_ID))
            assertTrue(request.firstValue.workSpec.input.getBoolean(GoogleHealthMealDeletionScheduler.KEY_OUTBOX, false))
            assertEquals(0, dao.fitbitDeletionAttempts("users/test-user/dataTypes/nutrition-log/dataPoints/77"))
        }
    }
}
