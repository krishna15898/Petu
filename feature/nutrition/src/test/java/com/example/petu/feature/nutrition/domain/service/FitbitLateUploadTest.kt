package com.example.petu.feature.nutrition.domain.service

import androidx.room.Room
import com.example.petu.core.backup.BackupStateGate
import com.example.petu.core.integrations.fitbit.FitbitAuthRepository
import com.example.petu.core.ui.feedback.ActionFeedback
import com.example.petu.feature.nutrition.data.db.AppDatabase
import com.example.petu.feature.nutrition.data.model.LoggedMeal
import com.example.petu.feature.nutrition.data.repository.RoomMealLoggerImpl
import com.example.petu.feature.nutrition.domain.model.NutrientDetail
import java.util.concurrent.Executor
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class FitbitLateUploadTest {
    private val context = RuntimeEnvironment.getApplication()
    private val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
        .allowMainThreadQueries().setQueryExecutor(Executor { it.run() })
        .setTransactionExecutor(Executor { it.run() }).build()
    private val dao = db.loggedMealDao()
    private val gate = BackupStateGate(context)
    private val meals = RoomMealLoggerImpl(dao, db.savedMealDao(), mock(), gate)
    private val auth = mock<FitbitAuthRepository>()
    private val feedback = mock<ActionFeedback>()
    private val service = FitbitLogService(auth, meals, feedback, gate)
    private suspend fun meal(): LoggedMeal {
        val value = LoggedMeal(foodName = "Synthetic meal", imageFileName = null, timestamp = 1234,
            nutrients = listOf(NutrientDetail("Calories",140.0,"kcal")))
        return value.copy(id=dao.insertLoggedMeal(value))
    }
    @After fun close() = db.close()

    private fun deleteDuringUpload(cancelCaller: Boolean) = runTest {
        val meal=meal();val entered=CompletableDeferred<Unit>();val response=CompletableDeferred<Result<Long>>()
        whenever(auth.getAccessToken()).thenReturn("synthetic-token")
        doSuspendableAnswer { entered.complete(Unit); response.await() }.whenever(auth).logFood(any())
        val upload=launch { service.logMealToFitbitIfConnected(meal) }
        entered.await();meals.deleteMealById(meal.id)
        assertNull(dao.getLoggedMealByIdOnce(meal.id));assertNull(dao.fitbitDeletionAttempts(77))
        if(cancelCaller) upload.cancel()
        response.complete(Result.success(77));upload.join()
        assertNull(dao.getLoggedMealByIdOnce(meal.id));assertEquals(0,dao.fitbitDeletionAttempts(77))
        verify(auth,times(1)).logFood(any());verify(auth,never()).deleteFoodLog(any())
        verifyNoInteractions(feedback)
    }
    @Test fun returnedIdIsQueuedAfterConcurrentLocalDeletion() = deleteDuringUpload(false)
    @Test fun cancellingTheAnalysisCallerCannotDiscardLateReturnedId() = deleteDuringUpload(true)

    @Test fun successfulUploadAttachesOnlyTheRemoteId() = runTest {
        val meal=meal();whenever(auth.getAccessToken()).thenReturn("synthetic-token")
        whenever(auth.logFood(any())).thenReturn(Result.success(77))
        service.logMealToFitbitIfConnected(meal)
        assertEquals(meal.copy(fitbitLogId=77),dao.getLoggedMealByIdOnce(meal.id));assertNull(dao.fitbitDeletionAttempts(77))
    }

    private fun changeDuringUpload(existingId: Long?) = runTest {
        val meal=meal();val entered=CompletableDeferred<Unit>();val response=CompletableDeferred<Result<Long>>()
        whenever(auth.getAccessToken()).thenReturn("synthetic-token")
        doSuspendableAnswer { entered.complete(Unit); response.await() }.whenever(auth).logFood(any())
        val upload=launch { service.logMealToFitbitIfConnected(meal) }
        entered.await();val newer=meal.copy(foodName="User's newer edit",timestamp=9876,fitbitLogId=existingId)
        meals.updateMeal(newer);existingId?.let { meals.attachFitbitLogOrQueueCleanup(meal.id,it) };response.complete(Result.success(77));upload.join()
        if(existingId==null) {
            assertEquals(newer.copy(fitbitLogId=77),dao.getLoggedMealByIdOnce(meal.id));assertNull(dao.fitbitDeletionAttempts(77))
        } else {
            assertEquals(newer,dao.getLoggedMealByIdOnce(meal.id))
            assertEquals(if(existingId==77L)null else 0,dao.fitbitDeletionAttempts(77))
        }
    }
    @Test fun remoteResponseDoesNotOverwriteConcurrentLocalFields() = changeDuringUpload(null)
    @Test fun secondCreatedIdIsCleanedUpWithoutReplacingAnAttachedId() = changeDuringUpload(88)
    @Test fun repeatedAlreadyAttachedIdIsNeverQueuedForDeletion() = changeDuringUpload(77)

    @Test fun staleUserEditCannotEraseTheReturnedLink() = runTest {
        val meal=meal();meals.attachFitbitLogOrQueueCleanup(meal.id,77)
        val edit=meal.copy(foodName="Later local edit")
        meals.updateMeal(edit)
        assertEquals(edit.copy(fitbitLogId=77),dao.getLoggedMealByIdOnce(meal.id))
        meals.deleteMealById(meal.id)
        assertEquals(0,dao.fitbitDeletionAttempts(77))
    }

    @Test fun staleSnapshotReplacesTheAttachedIdBeforeCreatingTheEditedLog() = runTest {
        val meal=meal();meals.attachFitbitLogOrQueueCleanup(meal.id,77)
        whenever(auth.getAccessToken()).thenReturn("synthetic-token")
        whenever(auth.deleteFoodLog(77)).thenReturn(Result.success(Unit))
        whenever(auth.logFood(any())).thenReturn(Result.success(99))
        service.logMealToFitbitIfConnected(meal)
        verify(auth).deleteFoodLog(77);verify(auth).logFood(any())
        assertEquals(99L,dao.getLoggedMealByIdOnce(meal.id)!!.fitbitLogId)
        assertNull(dao.fitbitDeletionAttempts(77))
    }

    @Test fun staleGenerationQueuesCleanupWithoutAttachingToARestoredRow() = runTest {
        val meal=meal()
        context.getSharedPreferences("backup_restore_state",0).edit().putLong("generation",1).commit()
        val restoredGate=BackupStateGate(context)
        val restored=RoomMealLoggerImpl(dao,db.savedMealDao(),mock(),restoredGate)
        restoredGate.withCommandGeneration(0) { restored.attachFitbitLogOrQueueCleanup(meal.id,77) }
        assertEquals(meal,dao.getLoggedMealByIdOnce(meal.id));assertEquals(0,dao.fitbitDeletionAttempts(77))
    }

    @Test fun alreadyDeletedMealNeverStartsAnUpload() = runTest {
        val meal=meal();meals.deleteMealById(meal.id)
        whenever(auth.getAccessToken()).thenReturn("synthetic-token")
        service.logMealToFitbitIfConnected(meal);verify(auth,never()).logFood(any())
    }
    @Test fun disconnectedAccountNeverUploads() = runTest {
        val meal=meal();whenever(auth.getAccessToken()).thenReturn(null)
        service.logMealToFitbitIfConnected(meal);verify(auth,never()).logFood(any())
        assertEquals(meal,dao.getLoggedMealByIdOnce(meal.id))
    }
    @Test fun failedUploadKeepsTheLocalMealAndDoesNotInventACleanupId() = runTest {
        val meal=meal();whenever(auth.getAccessToken()).thenReturn("synthetic-token")
        whenever(auth.logFood(any())).thenReturn(Result.failure(IllegalStateException("synthetic offline")))
        service.logMealToFitbitIfConnected(meal)
        val retained = dao.getLoggedMealByIdOnce(meal.id)!!
        assertEquals(meal, retained.copy(fitbitSyncError = null, fitbitSyncAttemptId = null))
        assertEquals(FitbitLogService.FAILURE_MESSAGE, retained.fitbitSyncError)
        assertNotNull(retained.fitbitSyncAttemptId)
        assertNull(dao.fitbitDeletionAttempts(77))
        verify(feedback).show(any())
    }
    private fun queuedSyncAfterPhotoCorrection(existingId: Long?) = runTest {
        val original = meal().copy(imageFileName = "original.jpg", fitbitLogId = existingId)
        meals.updateMeal(original)
        existingId?.let { meals.attachFitbitLogOrQueueCleanup(original.id,it) }
        assertTrue(meals.replaceMealPhoto(original.id, "original.jpg", "corrected.jpg"))
        whenever(auth.getAccessToken()).thenReturn("synthetic-token")
        whenever(auth.logFood(any())).thenReturn(Result.success(77))
        whenever(auth.deleteFoodLog(any())).thenReturn(Result.success(Unit))
        service.logMealToFitbitIfConnected(original)
        val expected = com.example.petu.core.integrations.fitbit.FitbitFoodLogEntry(
            foodName = original.foodName, timestampMillis = original.timestamp,
            nutrients = original.nutrients.associate { it.name to it.amount },
        )
        if (existingId == null) {
            verify(auth, times(1)).logFood(expected)
            verify(auth, never()).deleteFoodLog(any())
        } else {
            verify(auth, times(1)).deleteFoodLog(existingId)
            verify(auth, times(1)).logFood(expected)
        }
        assertEquals(original.copy(imageFileName = "corrected.jpg", fitbitLogId = 77),
            dao.getLoggedMealByIdOnce(original.id))
        verifyNoInteractions(feedback)
    }
    @Test fun photoCorrectionDoesNotDiscardAQueuedInitialFoodSync() = queuedSyncAfterPhotoCorrection(null)
    @Test fun photoCorrectionDoesNotDiscardAQueuedFoodUpdate() = queuedSyncAfterPhotoCorrection(88)

}
