package com.mrperfectlyfine.petu.feature.nutrition.domain.service

import androidx.room.Room
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.integrations.googlehealth.*
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import com.mrperfectlyfine.petu.feature.nutrition.data.db.AppDatabase
import com.mrperfectlyfine.petu.feature.nutrition.data.model.LoggedMeal
import com.mrperfectlyfine.petu.feature.nutrition.data.repository.RoomMealLoggerImpl
import java.util.UUID
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class GoogleHealthMigrationSafetyTest {
    @Test fun legacyNumericLinkRequiresReviewBeforeAnyRemoteMutation(): Unit = runBlocking {
        fixture { meals, remote, service ->
            val meal = LoggedMeal(foodName = "Legacy meal", imageFileName = null, timestamp = 1234,
                nutrients = emptyList(), fitbitLogId = 123)
            val saved = meal.copy(id = meals.logMeal(meal))
            service.logMealToGoogleHealthIfConnected(saved, false)
            val held = meals.getMealById(saved.id)!!
            assertEquals(123L, held.fitbitLogId)
            assertEquals(GoogleHealthLogService.REVIEW_MESSAGE, held.fitbitSyncError)
            verify(remote, never()).logFood(any()); verify(remote, never()).deleteFoodLog(any())
            assertTrue(meals.clearReviewedGoogleHealthSync(held))
            whenever(remote.logFood(any())).thenReturn(Result.success(name))
            service.logMealToGoogleHealthIfConnected(meals.getMealById(saved.id)!!, false)
            assertEquals(name, meals.getMealById(saved.id)!!.googleHealthLogName)
            assertNull(meals.getMealById(saved.id)!!.fitbitLogId)
            verify(remote, times(1)).logFood(any())
        }
    }

    @Test fun unconfirmedCreateSurvivesReopenAndNeverDuplicatesOnRetryOrNewEdits(): Unit = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val databaseName = "health-uncertain-${UUID.randomUUID()}"
        val gate = BackupStateGate(context)
        var db = Room.databaseBuilder(context, AppDatabase::class.java, databaseName).allowMainThreadQueries().build()
        val remote = remote()
        whenever(remote.logFood(any())).thenReturn(Result.failure(HealthWriteUnconfirmed("operations/test-pending")))
        try {
            var meals = RoomMealLoggerImpl(db.loggedMealDao(), db.savedMealDao(), mock(), gate)
            val original = LoggedMeal(foodName = "Meal", imageFileName = null, timestamp = 1234, nutrients = emptyList())
            val saved = original.copy(id = meals.logMeal(original))
            GoogleHealthLogService(remote, meals, ActionFeedback(), gate).logMealToGoogleHealthIfConnected(saved, false)
            assertNotNull(meals.getMealById(saved.id)!!.googleHealthWriteState)
            assertEquals("operations/test-pending", meals.getMealById(saved.id)!!.googleHealthOperationName)
            db.close(); db = Room.databaseBuilder(context, AppDatabase::class.java, databaseName).allowMainThreadQueries().build()
            meals = RoomMealLoggerImpl(db.loggedMealDao(), db.savedMealDao(), mock(), gate)
            val service = GoogleHealthLogService(remote, meals, ActionFeedback(), gate)
            service.logMealToGoogleHealthIfConnected(meals.getMealById(saved.id)!!, false)
            meals.updateMeal(saved.copy(foodName = "Edited after interruption"))
            service.logMealToGoogleHealthIfConnected(meals.getMealById(saved.id)!!, false)
            verify(remote, times(1)).logFood(any())
            val held = meals.getMealById(saved.id)!!
            assertNotNull(held.googleHealthWriteState)
            assertEquals("operations/test-pending", held.googleHealthOperationName)
            assertTrue(meals.clearReviewedGoogleHealthSync(held))
            whenever(remote.logFood(any())).thenReturn(Result.success(name))
            service.logMealToGoogleHealthIfConnected(meals.getMealById(saved.id)!!, false)
            val confirmed = meals.getMealById(saved.id)!!
            assertEquals(name, confirmed.googleHealthLogName); assertNull(confirmed.googleHealthWriteState)
            assertNull(confirmed.googleHealthOperationName); assertNull(confirmed.fitbitSyncError)
            verify(remote, times(2)).logFood(any())
        } finally { db.close(); context.deleteDatabase(databaseName) }
    }

    @Test fun ordinaryStaleEditsCannotClearAnUnconfirmedWriteAndStaleReviewCannotClearNewerData(): Unit = runBlocking {
        fixture { meals, _, _ ->
            val meal = LoggedMeal(foodName = "Meal", imageFileName = null, timestamp = 1234, nutrients = emptyList(),
                fitbitSyncAttemptId = "create-attempt", googleHealthWriteState = "create-attempt",
                googleHealthOperationName = "operations/pending")
            val saved = meal.copy(id = meals.logMeal(meal))
            meals.updateMeal(saved.copy(foodName = "New edit", googleHealthWriteState = null, googleHealthOperationName = null))
            val current = meals.getMealById(saved.id)!!
            assertEquals("create-attempt", current.googleHealthWriteState)
            assertEquals("operations/pending", current.googleHealthOperationName)
            assertFalse(meals.clearReviewedGoogleHealthSync(saved))
            assertEquals(current, meals.getMealById(saved.id))
        }
    }

    @Test fun unknownUploadJournalSurvivesLocalDeletionAndKeepsTheOriginalPayloadForReview(): Unit = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val databaseName = "health-orphan-${UUID.randomUUID()}"
        val gate = BackupStateGate(context)
        var db = Room.databaseBuilder(context, AppDatabase::class.java, databaseName).allowMainThreadQueries().build()
        try {
            val meals = RoomMealLoggerImpl(db.loggedMealDao(), db.savedMealDao(), mock(), gate)
            val remote = remote()
            val entered = kotlinx.coroutines.CompletableDeferred<Unit>()
            val release = kotlinx.coroutines.CompletableDeferred<Unit>()
            doSuspendableAnswer { entered.complete(Unit); release.await(); Result.failure<String>(HealthWriteUnconfirmed("operations/orphan")) }
                .whenever(remote).logFood(any())
            val original = LoggedMeal(foodName = "Original upload", imageFileName = null, timestamp = 1234, nutrients = emptyList())
            val saved = original.copy(id = meals.logMeal(original))
            val job = async(kotlinx.coroutines.Dispatchers.IO) {
                GoogleHealthLogService(remote, meals, ActionFeedback(), gate).logMealToGoogleHealthIfConnected(saved, false)
            }
            try {
                kotlinx.coroutines.withTimeout(10_000) { entered.await() }
                meals.updateMeal(saved.copy(foodName = "Later local edit", timestamp = 5678))
                meals.deleteMealById(saved.id)
            } finally { release.complete(Unit); job.await() }
            assertNull(meals.getMealById(saved.id))
            db.close(); db = Room.databaseBuilder(context, AppDatabase::class.java, databaseName).allowMainThreadQueries().build()
            val orphan = db.loggedMealDao().orphanGoogleHealthUploads().first().single()
            assertEquals("Original upload", orphan.foodName); assertEquals(1234L, orphan.timestamp)
            assertEquals("test-user", orphan.accountId); assertEquals("operations/orphan", orphan.operationName)
            verify(remote, times(1)).logFood(any()); verify(remote, never()).deleteFoodLog(any())
            db.loggedMealDao().completeGoogleHealthUpload(orphan.attemptId)
            assertTrue(db.loggedMealDao().orphanGoogleHealthUploads().first().isEmpty())
        } finally { db.close(); context.deleteDatabase(databaseName) }
    }

    @Test fun confirmedAttachmentAndJournalRetirementRollbackTogether(): Unit = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        try {
            val dao = db.loggedMealDao()
            val meal = LoggedMeal(foodName = "Confirmed meal", imageFileName = null, timestamp = 1234,
                nutrients = emptyList(), fitbitSyncAttemptId = "attempt")
            val id = dao.insertLoggedMeal(meal)
            assertTrue(dao.updateGoogleHealthWriteState(id, "attempt", false, null, "test-user"))
            db.openHelper.writableDatabase.execSQL("CREATE TRIGGER block_journal_retirement BEFORE DELETE ON google_health_uploads BEGIN SELECT RAISE(ABORT, 'synthetic storage failure'); END")
            try { dao.applyConfirmedGoogleHealthUpload(id, name, "attempt"); fail("Expected atomic rollback") }
            catch (_: android.database.sqlite.SQLiteException) { }
            val held = dao.getLoggedMealByIdOnce(id)!!
            assertNull(held.googleHealthLogName); assertEquals("attempt", held.googleHealthWriteState)
            db.openHelper.writableDatabase.execSQL("DROP TRIGGER block_journal_retirement")
            assertTrue(dao.applyConfirmedGoogleHealthUpload(id, name, "attempt"))
            assertEquals(name, dao.getLoggedMealByIdOnce(id)!!.googleHealthLogName)
            assertTrue(dao.orphanGoogleHealthUploads().first().isEmpty())
            dao.deleteLoggedMealById(id)
            dao.insertGoogleHealthUpload(com.mrperfectlyfine.petu.feature.nutrition.data.model.GoogleHealthUpload("late-attempt", "Deleted meal", 1234))
            assertFalse(dao.applyConfirmedGoogleHealthUpload(id, name, "late-attempt"))
            assertEquals(listOf(name), dao.pendingGoogleHealthDeletions().first())
            assertTrue(dao.orphanGoogleHealthUploads().first().isEmpty())
        } finally { db.close() }
    }

    private fun remote() = mock<GoogleHealthAuthRepository>().also {
        whenever(it.observeLinked()).thenReturn(flowOf(true)); whenever(it.observeUserId()).thenReturn(flowOf("test-user"))
    }
    private suspend fun fixture(block: suspend (RoomMealLoggerImpl, GoogleHealthAuthRepository, GoogleHealthLogService) -> Unit) {
        val context = RuntimeEnvironment.getApplication()
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).allowMainThreadQueries().build()
        try {
            val gate = BackupStateGate(context)
            val meals = RoomMealLoggerImpl(db.loggedMealDao(), db.savedMealDao(), mock(), gate)
            val remote = remote()
            block(meals, remote, GoogleHealthLogService(remote, meals, ActionFeedback(), gate))
        } finally { db.close() }
    }
    private val name = "users/test-user/dataTypes/nutrition-log/dataPoints/test-meal"
}
