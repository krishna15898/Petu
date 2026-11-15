package com.mrperfectlyfine.petu.feature.nutrition.domain.service

import androidx.room.Room
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.integrations.googlehealth.GoogleHealthAuthRepository
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import com.mrperfectlyfine.petu.feature.nutrition.data.db.AppDatabase
import com.mrperfectlyfine.petu.feature.nutrition.data.model.LoggedMeal
import com.mrperfectlyfine.petu.feature.nutrition.data.repository.RoomMealLoggerImpl
import com.mrperfectlyfine.petu.feature.nutrition.domain.model.NutrientDetail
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
class GoogleHealthLateUploadTest {
    private val context = RuntimeEnvironment.getApplication()
    private val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
        .allowMainThreadQueries().setQueryExecutor(Executor { it.run() })
        .setTransactionExecutor(Executor { it.run() }).build()
    private val dao = db.loggedMealDao()
    private val gate = BackupStateGate(context)
    private val meals = RoomMealLoggerImpl(dao, db.savedMealDao(), mock(), gate)
    private val auth = mock<GoogleHealthAuthRepository>()
    private val feedback = mock<ActionFeedback>()
    private val service = GoogleHealthLogService(auth, meals, feedback, gate)
    private suspend fun meal(): LoggedMeal {
        val value = LoggedMeal(foodName = "Synthetic meal", imageFileName = null, timestamp = 1234,
            nutrients = listOf(NutrientDetail("Calories",140.0,"kcal")))
        return value.copy(id=dao.insertLoggedMeal(value))
    }
    @After fun close() = db.close()

    private fun deleteDuringUpload(cancelCaller: Boolean) = runTest {
        val meal=meal();val entered=CompletableDeferred<Unit>();val response=CompletableDeferred<Result<String>>()
        whenever(auth.getAccessToken()).thenReturn("synthetic-token"); whenever(auth.observeLinked()).thenReturn(kotlinx.coroutines.flow.flowOf(true)); whenever(auth.observeUserId()).thenReturn(kotlinx.coroutines.flow.flowOf("test-user"))
        doSuspendableAnswer { entered.complete(Unit); response.await() }.whenever(auth).logFood(any())
        val upload=launch { service.logMealToGoogleHealthIfConnected(meal) }
        entered.await();meals.deleteMealById(meal.id)
        assertNull(dao.getLoggedMealByIdOnce(meal.id));assertNull(dao.fitbitDeletionAttempts("users/test-user/dataTypes/nutrition-log/dataPoints/77"))
        if(cancelCaller) upload.cancel()
        response.complete(Result.success("users/test-user/dataTypes/nutrition-log/dataPoints/77"));upload.join()
        assertNull(dao.getLoggedMealByIdOnce(meal.id));assertEquals(0,dao.fitbitDeletionAttempts("users/test-user/dataTypes/nutrition-log/dataPoints/77"))
        verify(auth,times(1)).logFood(any());verify(auth,never()).deleteFoodLog(any())
        verifyNoInteractions(feedback)
    }
    @Test fun returnedIdIsQueuedAfterConcurrentLocalDeletion() = deleteDuringUpload(false)
    @Test fun cancellingTheAnalysisCallerCannotDiscardLateReturnedId() = deleteDuringUpload(true)

    @Test fun successfulUploadAttachesOnlyTheRemoteId() = runTest {
        val meal=meal();whenever(auth.getAccessToken()).thenReturn("synthetic-token"); whenever(auth.observeLinked()).thenReturn(kotlinx.coroutines.flow.flowOf(true)); whenever(auth.observeUserId()).thenReturn(kotlinx.coroutines.flow.flowOf("test-user"))
        whenever(auth.logFood(any())).thenReturn(Result.success("users/test-user/dataTypes/nutrition-log/dataPoints/77"))
        service.logMealToGoogleHealthIfConnected(meal)
        assertEquals(meal.copy(googleHealthLogName="users/test-user/dataTypes/nutrition-log/dataPoints/77"),dao.getLoggedMealByIdOnce(meal.id));assertNull(dao.fitbitDeletionAttempts("users/test-user/dataTypes/nutrition-log/dataPoints/77"))
    }

    private fun changeDuringUpload(existingId: String?) = runTest {
        val meal=meal();val entered=CompletableDeferred<Unit>();val response=CompletableDeferred<Result<String>>()
        whenever(auth.getAccessToken()).thenReturn("synthetic-token"); whenever(auth.observeLinked()).thenReturn(kotlinx.coroutines.flow.flowOf(true)); whenever(auth.observeUserId()).thenReturn(kotlinx.coroutines.flow.flowOf("test-user"))
        doSuspendableAnswer { entered.complete(Unit); response.await() }.whenever(auth).logFood(any())
        val upload=launch { service.logMealToGoogleHealthIfConnected(meal) }
        entered.await();val newer=meal.copy(foodName="User's newer edit",timestamp=9876,googleHealthLogName=existingId)
        meals.updateMeal(newer);existingId?.let { meals.attachGoogleHealthLogOrQueueCleanup(meal.id,it) };response.complete(Result.success("users/test-user/dataTypes/nutrition-log/dataPoints/77"));upload.join()
        if(existingId==null) {
            assertEquals(newer.copy(googleHealthLogName="users/test-user/dataTypes/nutrition-log/dataPoints/77"),dao.getLoggedMealByIdOnce(meal.id));assertNull(dao.fitbitDeletionAttempts("users/test-user/dataTypes/nutrition-log/dataPoints/77"))
        } else {
            assertEquals(newer,dao.getLoggedMealByIdOnce(meal.id))
            assertEquals(if(existingId=="users/test-user/dataTypes/nutrition-log/dataPoints/77")null else 0,dao.fitbitDeletionAttempts("users/test-user/dataTypes/nutrition-log/dataPoints/77"))
        }
    }
    @Test fun remoteResponseDoesNotOverwriteConcurrentLocalFields() = changeDuringUpload(null)
    @Test fun secondCreatedIdIsCleanedUpWithoutReplacingAnAttachedId() = changeDuringUpload("users/test-user/dataTypes/nutrition-log/dataPoints/88")
    @Test fun repeatedAlreadyAttachedIdIsNeverQueuedForDeletion() = changeDuringUpload("users/test-user/dataTypes/nutrition-log/dataPoints/77")

    @Test fun staleUserEditCannotEraseTheReturnedLink() = runTest {
        val meal=meal();meals.attachGoogleHealthLogOrQueueCleanup(meal.id,"users/test-user/dataTypes/nutrition-log/dataPoints/77")
        val edit=meal.copy(foodName="Later local edit")
        meals.updateMeal(edit)
        assertEquals(edit.copy(googleHealthLogName="users/test-user/dataTypes/nutrition-log/dataPoints/77"),dao.getLoggedMealByIdOnce(meal.id))
        meals.deleteMealById(meal.id)
        assertEquals(0,dao.fitbitDeletionAttempts("users/test-user/dataTypes/nutrition-log/dataPoints/77"))
    }

    @Test fun staleSnapshotReplacesTheAttachedIdBeforeCreatingTheEditedLog() = runTest {
        val meal=meal();meals.attachGoogleHealthLogOrQueueCleanup(meal.id,"users/test-user/dataTypes/nutrition-log/dataPoints/77")
        whenever(auth.getAccessToken()).thenReturn("synthetic-token"); whenever(auth.observeLinked()).thenReturn(kotlinx.coroutines.flow.flowOf(true)); whenever(auth.observeUserId()).thenReturn(kotlinx.coroutines.flow.flowOf("test-user"))
        whenever(auth.deleteFoodLog("users/test-user/dataTypes/nutrition-log/dataPoints/77")).thenReturn(Result.success(Unit))
        whenever(auth.logFood(any())).thenReturn(Result.success("users/test-user/dataTypes/nutrition-log/dataPoints/99"))
        service.logMealToGoogleHealthIfConnected(meal)
        verify(auth).deleteFoodLog("users/test-user/dataTypes/nutrition-log/dataPoints/77");verify(auth).logFood(any())
        assertEquals("users/test-user/dataTypes/nutrition-log/dataPoints/99",dao.getLoggedMealByIdOnce(meal.id)!!.googleHealthLogName)
        assertNull(dao.fitbitDeletionAttempts("users/test-user/dataTypes/nutrition-log/dataPoints/77"))
    }

    @Test fun staleGenerationQueuesCleanupWithoutAttachingToARestoredRow() = runTest {
        val meal=meal()
        context.getSharedPreferences("backup_restore_state",0).edit().putLong("generation",1).commit()
        val restoredGate=BackupStateGate(context)
        val restored=RoomMealLoggerImpl(dao,db.savedMealDao(),mock(),restoredGate)
        restoredGate.withCommandGeneration(0) { restored.attachGoogleHealthLogOrQueueCleanup(meal.id,"users/test-user/dataTypes/nutrition-log/dataPoints/77") }
        assertEquals(meal,dao.getLoggedMealByIdOnce(meal.id));assertEquals(0,dao.fitbitDeletionAttempts("users/test-user/dataTypes/nutrition-log/dataPoints/77"))
    }

    @Test fun alreadyDeletedMealNeverStartsAnUpload() = runTest {
        val meal=meal();meals.deleteMealById(meal.id)
        whenever(auth.getAccessToken()).thenReturn("synthetic-token"); whenever(auth.observeLinked()).thenReturn(kotlinx.coroutines.flow.flowOf(true)); whenever(auth.observeUserId()).thenReturn(kotlinx.coroutines.flow.flowOf("test-user"))
        service.logMealToGoogleHealthIfConnected(meal);verify(auth,never()).logFood(any())
    }
    @Test fun disconnectedAccountNeverUploads() = runTest {
        val meal=meal();whenever(auth.getAccessToken()).thenReturn(null); whenever(auth.observeLinked()).thenReturn(kotlinx.coroutines.flow.flowOf(false)); whenever(auth.observeUserId()).thenReturn(kotlinx.coroutines.flow.flowOf(null))
        service.logMealToGoogleHealthIfConnected(meal);verify(auth,never()).logFood(any())
        assertEquals(meal,dao.getLoggedMealByIdOnce(meal.id))
    }
    @Test fun failedUploadKeepsTheLocalMealAndDoesNotInventACleanupId() = runTest {
        val meal=meal();whenever(auth.getAccessToken()).thenReturn("synthetic-token"); whenever(auth.observeLinked()).thenReturn(kotlinx.coroutines.flow.flowOf(true)); whenever(auth.observeUserId()).thenReturn(kotlinx.coroutines.flow.flowOf("test-user"))
        whenever(auth.logFood(any())).thenReturn(Result.failure(IllegalStateException("synthetic offline")))
        service.logMealToGoogleHealthIfConnected(meal)
        val retained = dao.getLoggedMealByIdOnce(meal.id)!!
        assertEquals(meal, retained.copy(fitbitSyncError = null, fitbitSyncAttemptId = null))
        assertEquals(GoogleHealthLogService.FAILURE_MESSAGE, retained.fitbitSyncError)
        assertNotNull(retained.fitbitSyncAttemptId)
        assertNull(dao.fitbitDeletionAttempts("users/test-user/dataTypes/nutrition-log/dataPoints/77"))
        verify(feedback).show(any())
    }
    private fun queuedSyncAfterPhotoCorrection(existingId: String?) = runTest {
        val original = meal().copy(imageFileName = "original.jpg", googleHealthLogName = existingId)
        meals.updateMeal(original)
        existingId?.let { meals.attachGoogleHealthLogOrQueueCleanup(original.id,it) }
        assertTrue(meals.replaceMealPhoto(original.id, "original.jpg", "corrected.jpg"))
        whenever(auth.getAccessToken()).thenReturn("synthetic-token"); whenever(auth.observeLinked()).thenReturn(kotlinx.coroutines.flow.flowOf(true)); whenever(auth.observeUserId()).thenReturn(kotlinx.coroutines.flow.flowOf("test-user"))
        whenever(auth.logFood(any())).thenReturn(Result.success("users/test-user/dataTypes/nutrition-log/dataPoints/77"))
        whenever(auth.deleteFoodLog(any())).thenReturn(Result.success(Unit))
        service.logMealToGoogleHealthIfConnected(original)
        val expected = com.mrperfectlyfine.petu.core.integrations.googlehealth.GoogleHealthFoodLogEntry(
            foodName = original.foodName, timestampMillis = original.timestamp,
            nutrients = original.nutrients.map { com.mrperfectlyfine.petu.core.integrations.googlehealth.HealthNutrient(it.name, it.amount, it.unit) },
            expectedUserId = "test-user",
        )
        if (existingId == null) {
            verify(auth, times(1)).logFood(expected)
            verify(auth, never()).deleteFoodLog(any())
        } else {
            verify(auth, times(1)).deleteFoodLog(existingId)
            verify(auth, times(1)).logFood(expected)
        }
        assertEquals(original.copy(imageFileName = "corrected.jpg", googleHealthLogName = "users/test-user/dataTypes/nutrition-log/dataPoints/77"),
            dao.getLoggedMealByIdOnce(original.id))
        verifyNoInteractions(feedback)
    }
    @Test fun photoCorrectionDoesNotDiscardAQueuedInitialFoodSync() = queuedSyncAfterPhotoCorrection(null)
    @Test fun photoCorrectionDoesNotDiscardAQueuedFoodUpdate() = queuedSyncAfterPhotoCorrection("users/test-user/dataTypes/nutrition-log/dataPoints/88")

}
