package com.mrperfectlyfine.petu.feature.nutrition.domain.async

import android.content.Context
import com.mrperfectlyfine.petu.core.backup.BackupEngine
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.miniapp.BackupContributor
import com.mrperfectlyfine.petu.core.miniapp.BackupReadContext
import com.mrperfectlyfine.petu.core.miniapp.BackupWriteContext
import com.mrperfectlyfine.petu.feature.nutrition.data.dto.ParsedNutritionResponse
import com.mrperfectlyfine.petu.feature.nutrition.domain.model.NutrientDetail
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import androidx.work.Data
import androidx.work.ForegroundUpdater
import androidx.work.ListenableWorker.Result
import androidx.work.WorkerParameters
import androidx.work.impl.utils.futures.SettableFuture
import com.mrperfectlyfine.petu.core.ai.task.LlmService
import com.mrperfectlyfine.petu.core.ai.provider.LlmPart
import com.mrperfectlyfine.petu.core.common.AppError
import com.mrperfectlyfine.petu.core.common.AppResult
import com.mrperfectlyfine.petu.feature.nutrition.data.model.LoggedMeal
import com.mrperfectlyfine.petu.feature.nutrition.data.model.MealInputContext
import com.mrperfectlyfine.petu.feature.nutrition.data.model.SavedMeal
import com.mrperfectlyfine.petu.feature.nutrition.data.model.inputContext
import com.mrperfectlyfine.petu.feature.nutrition.domain.ai.NutritionTasks
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.MealLogger
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.ImagePersistor
import java.io.File
import java.util.UUID
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.async
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class NutritionLocalAnalysisWorkerTest {
    @Test fun outageFailsImmediatelyAndFailedGenerationCannotRunAgain() = runBlocking {
        val meals = mock<MealLogger>()
        var stored = LoggedMeal(id = 7, foodName = "Two eggs", imageFileName = null, timestamp = 0,
            nutrients = emptyList(), analysisInputText = "Two eggs", analysisModelId = "gemini-2.5-flash",
            analysisJobId = "job", analysisStatus = NutritionLocalAnalysisScheduler.STATUS_PENDING)
        whenever(meals.getMealById(7)).thenAnswer { stored }
        whenever(meals.updateMeal(any())).thenAnswer { stored = it.getArgument(0); Unit }
        val llm = mock<LlmService>()
        whenever(llm.executeWithModelId(eq("gemini-2.5-flash"), eq(NutritionTasks.analyzeText), isNull(), any()))
            .thenReturn(AppResult.Failure(AppError.Network(null)))
        val params = mock<WorkerParameters>()
        whenever(params.id).thenReturn(UUID.randomUUID())
        whenever(params.inputData).thenReturn(Data.Builder()
            .putLong(NutritionLocalAnalysisScheduler.KEY_MEAL_ID, 7)
            .putString(NutritionLocalAnalysisScheduler.KEY_JOB_ID, "job").build())
        val foreground = mock<ForegroundUpdater>()
        whenever(foreground.setForegroundAsync(any(), any(), any())).thenReturn(SettableFuture.create<Void>().also { it.set(null) })
        whenever(params.foregroundUpdater).thenReturn(foreground)
        val worker = NutritionLocalAnalysisWorker(RuntimeEnvironment.getApplication(), params, llm, meals, mock(), mock(), com.mrperfectlyfine.petu.core.backup.BackupStateGate(RuntimeEnvironment.getApplication()))
        assertEquals(Result.failure(), worker.doWork())
        assertEquals(NutritionLocalAnalysisScheduler.STATUS_FAILED, stored.analysisStatus)
        assertEquals("Two eggs", stored.analysisInputText)
        assertEquals("job", stored.analysisJobId)
        assertNotNull(stored.analysisError)
        assertEquals(Result.success(), worker.doWork())
        verify(llm, times(1)).executeWithModelId(eq("gemini-2.5-flash"), eq(NutritionTasks.analyzeText), isNull(), any())
        Unit
    }
    @Test fun visionEditSendsTheOriginalFavouriteAndPhoto() = runBlocking {
        assertEditUsesSavedDraft("local-gemma4-e2b", attachPhoto = true)
    }

    @Test fun textOnlyEditSendsTheOriginalFavouriteWithoutReadingItsPhoto() = runBlocking {
        assertEditUsesSavedDraft("local-qwen3-0.6b-direct", attachPhoto = false)
    }

    private suspend fun assertEditUsesSavedDraft(modelId: String, attachPhoto: Boolean) {
        val favourite = SavedMeal(name = "Weekend breakfast", imageUrl = "photo.jpg", nutrients = emptyList(),
            calories = 230.0, protein = 14.0, carbs = 18.0, fat = 11.0, originalDescription = "Two fried eggs, toast and jam")
        val meals = mock<MealLogger>()
        val original = LoggedMeal(id = 7, foodName = "Two eggs", imageFileName = "photo.jpg", timestamp = 1234,
            nutrients = listOf(NutrientDetail("Calories", 150.0, "kcal")), googleHealthLogName = "users/test-user/dataTypes/nutrition-log/dataPoints/88",
            analysisModelId = modelId, analysisJobId = "job", analysisStatus = "PENDING",
            analysisInputText = "{\"foodName\":\"Two eggs with toast\",\"nutrients\":[]}",
            analysisEditInstruction = "Only one egg", originalContext = favourite.inputContext())
        var stored = original
        whenever(meals.getMealById(7)).thenAnswer { stored }
        whenever(meals.updateMeal(any())).thenAnswer { stored = it.getArgument(0); Unit }
        val llm = mock<LlmService>()
        val edited = ParsedNutritionResponse("One egg", listOf(NutrientDetail("Calories", 75.0, "kcal")))
        whenever(llm.executeWithModelId(eq(modelId), eq(NutritionTasks.editWithAi), isNull(), any()))
            .thenReturn(AppResult.Success(edited))
        val fitbit = mock<com.mrperfectlyfine.petu.feature.nutrition.domain.service.GoogleHealthLogService>()
        val images = mock<ImagePersistor>()
        val photoBytes = byteArrayOf(1, 2, 3)
        val photo = File(RuntimeEnvironment.getApplication().cacheDir, "edit-meal.jpg").apply { writeBytes(photoBytes) }
        whenever(images.getImageFile("photo.jpg")).thenReturn(photo)
        val worker = NutritionLocalAnalysisWorker(RuntimeEnvironment.getApplication(), params(), llm, meals,
            images, fitbit, BackupStateGate(RuntimeEnvironment.getApplication()))
        assertEquals(Result.success(), worker.doWork())
        assertEquals(original.id, stored.id); assertEquals(original.timestamp, stored.timestamp)
        assertEquals(original.imageFileName, stored.imageFileName); assertEquals(original.googleHealthLogName, stored.googleHealthLogName)
        assertEquals(original.originalContext, stored.originalContext)
        assertEquals("One egg", stored.foodName); assertEquals(75.0, stored.nutrients.first().amount, 0.0)
        assertNull(stored.analysisStatus); assertNull(stored.analysisEditInstruction); assertNull(stored.analysisInputText)
        val parts = argumentCaptor<List<LlmPart>>()
        verify(llm).executeWithModelId(eq(modelId), eq(NutritionTasks.editWithAi), isNull(), parts.capture())
        val prompt = (parts.firstValue.first() as LlmPart.Text).text
        listOf("Two eggs with toast", "Weekend breakfast", "230.0", "Two fried eggs, toast and jam", "Only one egg")
            .forEach { assertTrue("Expected '$it' in meal edit prompt", prompt.contains(it)) }
        if (attachPhoto) {
            assertArrayEquals(photoBytes, (parts.firstValue[1] as LlmPart.Image).jpegBytes)
            verify(images).getImageFile("photo.jpg")
        } else {
            assertEquals(1, parts.firstValue.size)
            verifyNoInteractions(images)
        }
        verify(fitbit).logMealToGoogleHealthIfConnected(stored, false)
    }

    @Test fun photoAnalysisSendsTheDescriptionAndPhotoTogether() = runBlocking {
        val context: Context = RuntimeEnvironment.getApplication()
        val description = "Apple juice, no added sugar"
        val modelId = "gemini-2.5-flash"
        val photoBytes = byteArrayOf(1, 2, 3)
        val photo = File(context.cacheDir, "described-meal.jpg").apply { writeBytes(photoBytes) }
        val images = mock<ImagePersistor>()
        whenever(images.getImageFile("photo.jpg")).thenReturn(photo)
        var stored = LoggedMeal(7, "Analyzing meal", "photo.jpg", 1234, emptyList(),
            originalContext = MealInputContext(description = description),
            analysisModelId = modelId, analysisJobId = "job", analysisStatus = "PENDING")
        val meals = mock<MealLogger>()
        whenever(meals.getMealById(7)).thenAnswer { stored }
        whenever(meals.updateMeal(any())).thenAnswer { stored = it.getArgument(0); Unit }
        val llm = mock<LlmService>()
        val analysis = ParsedNutritionResponse("Apple juice", listOf(NutrientDetail("Calories", 110.0, "kcal")))
        whenever(llm.executeWithModelId(eq(modelId), eq(NutritionTasks.analyzeImage), isNull(), any()))
            .thenReturn(AppResult.Success(analysis))
        val health = mock<com.mrperfectlyfine.petu.feature.nutrition.domain.service.GoogleHealthLogService>()
        whenever(health.isSyncDisabled).thenReturn(true)
        val worker = NutritionLocalAnalysisWorker(context, params(), llm, meals, images, health, BackupStateGate(context))

        assertEquals(Result.success(), worker.doWork())

        val parts = argumentCaptor<List<LlmPart>>()
        verify(llm).executeWithModelId(eq(modelId), eq(NutritionTasks.analyzeImage), isNull(), parts.capture())
        assertEquals(2, parts.firstValue.size)
        assertTrue((parts.firstValue[0] as LlmPart.Text).text.contains(description))
        assertArrayEquals(photoBytes, (parts.firstValue[1] as LlmPart.Image).jpegBytes)
        assertEquals(description, stored.originalContext?.description)
        assertEquals(1234L, stored.timestamp)
        assertNull(stored.analysisStatus)
    }

    @Test fun textAnalysisKeepsTheFullDescriptionForTheNextEdit() = runBlocking {
        val description = "Two eggs cooked in a little butter, with seeded toast and strawberry jam"
        val modelId = "local-qwen3-0.6b-direct"
        var stored = LoggedMeal(7, "Breakfast", null, 1234, emptyList(), analysisInputText = description,
            analysisModelId = modelId, analysisJobId = "job", analysisStatus = "PENDING")
        val meals = mock<MealLogger>()
        whenever(meals.getMealById(7)).thenAnswer { stored }
        whenever(meals.updateMeal(any())).thenAnswer { stored = it.getArgument(0); Unit }
        val llm = mock<LlmService>()
        val analysis = ParsedNutritionResponse("Eggs with toast", listOf(NutrientDetail("Calories", 240.0, "kcal")))
        whenever(llm.executeWithModelId(eq(modelId), eq(NutritionTasks.analyzeText), isNull(), any()))
            .thenReturn(AppResult.Success(analysis))
        val context: Context = RuntimeEnvironment.getApplication()
        val health = mock<com.mrperfectlyfine.petu.feature.nutrition.domain.service.GoogleHealthLogService>()
        whenever(health.isSyncDisabled).thenReturn(true)
        val worker = NutritionLocalAnalysisWorker(context, params(), llm, meals, mock(), health, BackupStateGate(context))
        val result = worker.doWork()
        assertEquals(stored.analysisError.orEmpty(), Result.success(), result)
        assertNull(stored.analysisInputText)
        assertEquals(description, stored.originalContext?.description)

        stored = stored.copy(analysisModelId = modelId, analysisJobId = "job", analysisStatus = "PENDING",
            analysisEditInstruction = "I had two of those", analysisInputText = kotlinx.serialization.json.Json.encodeToString(analysis))
        whenever(llm.executeWithModelId(eq(modelId), eq(NutritionTasks.editWithAi), isNull(), any()))
            .thenReturn(AppResult.Success(analysis))
        assertEquals(Result.success(), worker.doWork())
        val parts = argumentCaptor<List<LlmPart>>()
        verify(llm).executeWithModelId(eq(modelId), eq(NutritionTasks.editWithAi), isNull(), parts.capture())
        val prompt = (parts.firstValue.single() as LlmPart.Text).text
        assertTrue(prompt.contains(description))
        assertTrue(prompt.contains("I had two of those"))
        assertEquals(description, stored.originalContext?.description)
    }

    @Test fun successfulEditWithRejectedGoogleHealthSyncKeepsRetryWithoutRunningAiAgain() = runBlocking {
        val context: Context = RuntimeEnvironment.getApplication()
        val gate = BackupStateGate(context)
        val meals = mock<MealLogger>()
        var stored = LoggedMeal(id = 7, foodName = "Two eggs", imageFileName = null, timestamp = 1234,
            nutrients = listOf(NutrientDetail("Calories", 150.0, "kcal")), googleHealthLogName = "users/test-user/dataTypes/nutrition-log/dataPoints/88",
            analysisModelId = "local-gemma4-e2b", analysisJobId = "job", analysisStatus = "PENDING",
            analysisEditInstruction = "Only one egg")
        whenever(meals.getMealById(7)).thenAnswer { stored }
        whenever(meals.updateMeal(any())).thenAnswer { stored = it.getArgument(0); Unit }
        val llm = mock<LlmService>()
        whenever(llm.executeWithModelId(eq("local-gemma4-e2b"), eq(NutritionTasks.editWithAi), isNull(), any()))
            .thenReturn(AppResult.Success(ParsedNutritionResponse("One egg", listOf(NutrientDetail("Calories", 75.0, "kcal")))))
        val remote = mock<com.mrperfectlyfine.petu.core.integrations.googlehealth.GoogleHealthAuthRepository>()
        whenever(remote.getAccessToken()).thenReturn("synthetic-token"); whenever(remote.observeLinked()).thenReturn(kotlinx.coroutines.flow.flowOf(true)); whenever(remote.observeUserId()).thenReturn(kotlinx.coroutines.flow.flowOf("test-user"))
        whenever(remote.deleteFoodLog(eq("users/test-user/dataTypes/nutrition-log/dataPoints/88"))).thenReturn(kotlin.Result.failure(java.io.IOException("synthetic rejection")))
        val feedback = mock<com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback>()
        val service = com.mrperfectlyfine.petu.feature.nutrition.domain.service.GoogleHealthLogService(
            remote, meals, feedback, gate)
        val worker = NutritionLocalAnalysisWorker(context, params(), llm, meals, mock(), service, gate)
        assertEquals(Result.success(), worker.doWork())
        assertEquals("One egg", stored.foodName)
        verifyNoInteractions(feedback)
        assertEquals(75.0, stored.nutrients.first().amount, 0.0)
        assertNull(stored.analysisStatus)
        assertNull(stored.analysisEditInstruction)
        assertEquals(com.mrperfectlyfine.petu.feature.nutrition.domain.service.GoogleHealthLogService.FAILURE_MESSAGE, stored.fitbitSyncError)
        assertNotNull(stored.fitbitSyncAttemptId)
        val notifications = org.robolectric.Shadows.shadowOf(context.getSystemService(android.app.NotificationManager::class.java)).allNotifications
        assertTrue(notifications.any { it.extras.getString(android.app.Notification.EXTRA_TITLE)?.startsWith("Meal analyzed:") == true })
        assertTrue(notifications.none { it.extras.getString(android.app.Notification.EXTRA_TITLE) == "Meal saved; GoogleHealth sync needs attention" })
        assertEquals(Result.success(), worker.doWork())
        verify(remote, times(1)).deleteFoodLog(eq("users/test-user/dataTypes/nutrition-log/dataPoints/88"))
        whenever(remote.deleteFoodLog(eq("users/test-user/dataTypes/nutrition-log/dataPoints/88"))).thenReturn(kotlin.Result.success(Unit))
        whenever(meals.clearDeletedGoogleHealthLog(eq(7), eq("users/test-user/dataTypes/nutrition-log/dataPoints/88"))).thenAnswer { stored = stored.copy(googleHealthLogName = null); Unit }
        whenever(remote.logFood(any())).thenReturn(kotlin.Result.success("users/test-user/dataTypes/nutrition-log/dataPoints/77"))
        whenever(meals.applyConfirmedGoogleHealthUpload(eq(7), eq("users/test-user/dataTypes/nutrition-log/dataPoints/77"), any())).thenAnswer { stored = stored.copy(googleHealthLogName = "users/test-user/dataTypes/nutrition-log/dataPoints/77", googleHealthWriteState = null); Unit }
        doSuspendableAnswer { invocation ->
            stored = stored.copy(googleHealthWriteState = if (invocation.getArgument<Boolean>(2)) null else invocation.getArgument<String>(1))
            true
        }.whenever(meals).updateGoogleHealthWriteState(any(), any(), any(), anyOrNull(), anyOrNull())
        service.logMealToGoogleHealthIfConnected(stored)
        assertNull(stored.fitbitSyncError)
        assertNull(stored.fitbitSyncAttemptId)
        verify(remote, times(2)).deleteFoodLog(eq("users/test-user/dataTypes/nutrition-log/dataPoints/88"))
        verify(llm, times(1)).executeWithModelId(eq("local-gemma4-e2b"), eq(NutritionTasks.editWithAi), isNull(), any())
        Unit
    }

    @Test fun failedEditRetainsInstructionAndOriginalNutrientsWithoutAutomaticRetry() = runBlocking {
        val meals = mock<MealLogger>()
        val original = LoggedMeal(id = 7, foodName = "Two eggs", imageFileName = null, timestamp = 1234,
            nutrients = listOf(NutrientDetail("Calories", 150.0, "kcal")),
            analysisModelId = "local-gemma4-e2b", analysisJobId = "job", analysisStatus = "PENDING",
            analysisEditInstruction = "Only one egg")
        var stored = original
        whenever(meals.getMealById(7)).thenAnswer { stored }
        whenever(meals.updateMeal(any())).thenAnswer { stored = it.getArgument(0); Unit }
        val llm = mock<LlmService>()
        whenever(llm.executeWithModelId(eq("local-gemma4-e2b"), eq(NutritionTasks.editWithAi), isNull(), any()))
            .thenReturn(AppResult.Failure(AppError.Network(null)))
        val fitbit = mock<com.mrperfectlyfine.petu.feature.nutrition.domain.service.GoogleHealthLogService>()
        val worker = NutritionLocalAnalysisWorker(RuntimeEnvironment.getApplication(), params(), llm, meals,
            mock(), fitbit, BackupStateGate(RuntimeEnvironment.getApplication()))
        assertEquals(Result.failure(), worker.doWork())
        assertEquals("FAILED", stored.analysisStatus); assertEquals(original.nutrients, stored.nutrients)
        assertEquals(original.analysisEditInstruction, stored.analysisEditInstruction)
        assertEquals(Result.success(), worker.doWork())
        verify(llm, times(1)).executeWithModelId(eq("local-gemma4-e2b"), eq(NutritionTasks.editWithAi), isNull(), any())
        verifyNoInteractions(fitbit)
    }

    private fun params(): WorkerParameters {
        val params = mock<WorkerParameters>()
        whenever(params.id).thenReturn(UUID.randomUUID())
        whenever(params.inputData).thenReturn(Data.Builder()
            .putLong(NutritionLocalAnalysisScheduler.KEY_MEAL_ID, 7)
            .putString(NutritionLocalAnalysisScheduler.KEY_JOB_ID, "job").build())
        val foreground = mock<ForegroundUpdater>()
        whenever(foreground.setForegroundAsync(any(), any(), any()))
            .thenReturn(SettableFuture.create<Void>().also { it.set(null) })
        whenever(params.foregroundUpdater).thenReturn(foreground)
        return params
    }

    @Test fun interruptedRecoveryLeavesExistingJobUntouchedAndNeverCallsProvider() = runBlocking {
        val context: Context = RuntimeEnvironment.getApplication()
        context.getSharedPreferences("backup_restore_state", Context.MODE_PRIVATE).edit()
            .putBoolean("recovery_required", true).commit()
        val gate = BackupStateGate(context)
        val meals = mock<MealLogger>()
        val llm = mock<LlmService>()
        val worker = NutritionLocalAnalysisWorker(context, params(), llm, meals, mock(), mock(), gate)
        assertEquals(Result.failure(), worker.doWork())
        verifyNoInteractions(meals, llm)
    }

    @Test fun providerResultFromBeforeImportCannotOverwriteRestoredMealEvenWithSameJobId() = runBlocking {
        val context: Context = RuntimeEnvironment.getApplication()
        val gate = BackupStateGate(context)
        val engine = BackupEngine(context, gate)
        val meals = mock<MealLogger>()
        var stored = LoggedMeal(id = 7, foodName = "Old input", imageFileName = null, timestamp = 0,
            nutrients = emptyList(), analysisInputText = "Old input", analysisModelId = "gemini-2.5-flash",
            analysisJobId = "job", analysisStatus = NutritionLocalAnalysisScheduler.STATUS_PENDING)
        whenever(meals.getMealById(7)).thenAnswer { stored }
        whenever(meals.updateMeal(any())).thenAnswer { stored = it.getArgument(0); Unit }
        val restored = stored.copy(foodName = "Restored input", analysisInputText = "Restored input")
        val contributor = object : BackupContributor {
            override val domain = "fixture"
            override val version = 1
            override suspend fun export(ctx: BackupWriteContext): JsonElement = JsonPrimitive("fixture")
            override suspend fun import(payload: JsonElement, payloadVersion: Int, ctx: BackupReadContext) { stored = restored }
        }
        val archive = ByteArrayOutputStream().also {
            assertTrue(engine.export(it, listOf(contributor), 1) is AppResult.Success)
        }.toByteArray()
        val llm = mock<LlmService>()
        whenever(llm.executeWithModelId(eq("gemini-2.5-flash"), eq(NutritionTasks.analyzeText), isNull(), any()))
            .thenAnswer {
                runBlocking {
                    assertTrue(engine.import(ByteArrayInputStream(archive), listOf(contributor)) is AppResult.Success)
                }
                AppResult.Success(ParsedNutritionResponse("Stale AI result", listOf(NutrientDetail("Calories", 100.0, "kcal"))))
            }
        val worker = NutritionLocalAnalysisWorker(context, params(), llm, meals, mock(), mock(), gate)
        assertEquals(Result.failure(), worker.doWork())
        assertEquals(restored, stored)
        verify(meals, times(1)).updateMeal(any()) // Only the initial RUNNING commit, before restore.
        Unit
    }

    @Test fun restoredWorkerWaitsForImportThenClaimsFreshPendingInput() = runBlocking {
        val context: Context = RuntimeEnvironment.getApplication()
        val gate = BackupStateGate(context)
        val engine = BackupEngine(context, gate)
        val meals = mock<MealLogger>()
        var stored = LoggedMeal(id = 7, foodName = "Restored eggs", imageFileName = null, timestamp = 0,
            nutrients = emptyList(), analysisInputText = "Restored eggs", analysisModelId = "gemini-2.5-flash",
            analysisJobId = "job", analysisStatus = NutritionLocalAnalysisScheduler.STATUS_PENDING)
        whenever(meals.getMealById(7)).thenAnswer { stored }
        whenever(meals.updateMeal(any())).thenAnswer { stored = it.getArgument(0); Unit }
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val contributor = object : BackupContributor {
            override val domain = "fixture"
            override val version = 1
            override suspend fun export(ctx: BackupWriteContext): JsonElement = JsonPrimitive("fixture")
            override suspend fun import(payload: JsonElement, payloadVersion: Int, ctx: BackupReadContext) {
                entered.complete(Unit)
                release.await()
            }
        }
        val archive = ByteArrayOutputStream().also {
            assertTrue(engine.export(it, listOf(contributor), 1) is AppResult.Success)
        }.toByteArray()
        val llm = mock<LlmService>()
        whenever(llm.executeWithModelId(eq("gemini-2.5-flash"), eq(NutritionTasks.analyzeText), isNull(), any()))
            .thenReturn(AppResult.Failure(AppError.Network(null)))
        val worker = NutritionLocalAnalysisWorker(context, params(), llm, meals, mock(), mock(), gate)
        val restoring = async { engine.import(ByteArrayInputStream(archive), listOf(contributor)) }
        entered.await()
        val running = async(start = CoroutineStart.UNDISPATCHED) { worker.doWork() }
        assertFalse(running.isCompleted)
        verifyNoInteractions(meals, llm)
        release.complete(Unit)
        assertTrue(restoring.await() is AppResult.Success)
        assertEquals(Result.failure(), running.await())
        assertEquals(NutritionLocalAnalysisScheduler.STATUS_FAILED, stored.analysisStatus)
        assertEquals("Restored eggs", stored.analysisInputText)
        verify(llm, times(1)).executeWithModelId(eq("gemini-2.5-flash"), eq(NutritionTasks.analyzeText), isNull(), any())
        Unit
    }

    @Test fun deletedMealCannotPublishLateSuccessFailureOrException() = runBlocking {
        for (outcome in listOf("success", "failure", "exception")) {
            val context: Context = RuntimeEnvironment.getApplication()
            val meals = mock<MealLogger>()
            var stored: LoggedMeal? = LoggedMeal(id = 7, foodName = "Synthetic meal", imageFileName = null,
                timestamp = 0, nutrients = emptyList(), analysisInputText = "Synthetic meal",
                analysisModelId = "gemini-2.5-flash", analysisJobId = "job", analysisStatus = "PENDING")
            whenever(meals.getMealById(7)).thenAnswer { stored }
            whenever(meals.updateMeal(any())).thenAnswer { stored = it.getArgument(0); Unit }
            val llm = mock<LlmService>()
            val entered = CompletableDeferred<Unit>()
            val release = CompletableDeferred<Unit>()
            whenever(llm.executeWithModelId(eq("gemini-2.5-flash"), eq(NutritionTasks.analyzeText), isNull(), any())) doSuspendableAnswer {
                entered.complete(Unit); release.await()
                when (outcome) {
                    "success" -> AppResult.Success(ParsedNutritionResponse("Synthetic result", emptyList()))
                    "failure" -> AppResult.Failure(AppError.Network(null))
                    else -> throw IllegalStateException("synthetic failure")
                }
            }
            val fitbit = mock<com.mrperfectlyfine.petu.feature.nutrition.domain.service.GoogleHealthLogService>()
            val worker = NutritionLocalAnalysisWorker(context, params(), llm, meals, mock(), fitbit, BackupStateGate(context))
            val running = async { worker.doWork() }
            entered.await()
            stored = null
            release.complete(Unit)
            running.await()
            assertNull(stored)
            verify(meals, times(1)).updateMeal(any()) // RUNNING only, no resurrection.
            verifyNoInteractions(fitbit)
            assertTrue(org.robolectric.Shadows.shadowOf(context.getSystemService(android.app.NotificationManager::class.java)).allNotifications.isEmpty())
        }
    }

    @Test fun uncertainHealthUploadDoesNotSuppressSuccessfulAnalysisNotification() = healthSyncCompletion(false)
    @Test fun newerMealEditStillSuppressesTheOlderAnalysisNotification() = healthSyncCompletion(true)

    private fun healthSyncCompletion(superseded: Boolean): Unit = runBlocking {
        val context: Context = RuntimeEnvironment.getApplication()
        val manager = context.getSystemService(android.app.NotificationManager::class.java)
        manager.cancelAll()
        val meals = mock<MealLogger>()
        var stored = LoggedMeal(id = 7, foodName = "Two eggs", imageFileName = null, timestamp = 1234,
            nutrients = listOf(NutrientDetail("Calories", 150.0, "kcal")),
            analysisModelId = "local-gemma4-e2b", analysisJobId = "job", analysisStatus = "PENDING",
            analysisEditInstruction = "Only one egg")
        whenever(meals.getMealById(7)).thenAnswer { stored }
        whenever(meals.updateMeal(any())).thenAnswer { stored = it.getArgument(0); Unit }
        val llm = mock<LlmService>()
        whenever(llm.executeWithModelId(eq("local-gemma4-e2b"), eq(NutritionTasks.editWithAi), isNull(), any()))
            .thenReturn(AppResult.Success(ParsedNutritionResponse("One egg", listOf(NutrientDetail("Calories", 75.0, "kcal")))))
        val health = mock<com.mrperfectlyfine.petu.feature.nutrition.domain.service.GoogleHealthLogService>()
        whenever(health.isConnected()).thenReturn(true)
        doSuspendableAnswer {
            stored = stored.copy(googleHealthWriteState = "uncertain-attempt", googleHealthOperationName = "operations/pending",
                fitbitSyncError = "Check Google Health", fitbitSyncAttemptId = "uncertain-attempt",
                foodName = if (superseded) "User's newer meal" else stored.foodName)
            Unit
        }.whenever(health).logMealToGoogleHealthIfConnected(any(), eq(false))
        val worker = NutritionLocalAnalysisWorker(context, params(), llm, meals, mock(), health, BackupStateGate(context))
        assertEquals(Result.success(), worker.doWork())
        assertNull(stored.analysisStatus)
        assertEquals(75.0, stored.nutrients.first().amount, 0.0)
        assertEquals("uncertain-attempt", stored.googleHealthWriteState)
        assertEquals("operations/pending", stored.googleHealthOperationName)
        val completion = org.robolectric.Shadows.shadowOf(manager).allNotifications.any {
            it.extras.getString(android.app.Notification.EXTRA_TITLE)?.startsWith("Meal analyzed:") == true
        }
        assertEquals(!superseded, completion)
        verify(llm, times(1)).executeWithModelId(eq("local-gemma4-e2b"), eq(NutritionTasks.editWithAi), isNull(), any())
    }

}
