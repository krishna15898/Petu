package com.example.petu.feature.nutrition.domain.async

import androidx.work.Data
import androidx.work.ForegroundUpdater
import androidx.work.ListenableWorker.Result
import androidx.work.WorkerParameters
import androidx.work.impl.utils.futures.SettableFuture
import com.example.petu.core.ai.task.LlmService
import com.example.petu.core.common.AppError
import com.example.petu.core.common.AppResult
import com.example.petu.feature.nutrition.data.model.LoggedMeal
import com.example.petu.feature.nutrition.domain.ai.NutritionTasks
import com.example.petu.feature.nutrition.domain.repository.MealLogger
import java.util.UUID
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
class NutritionLocalAnalysisWorkerTest {
    @Test fun outageFailsImmediatelyAndFailedGenerationCannotRunAgain() = runBlocking {
        val meals = mock<MealLogger>()
        var stored = LoggedMeal(id = 7, foodName = "Two eggs", imageFileName = null, timestamp = 0,
            nutrients = emptyList(), analysisInputText = "Two eggs", analysisModelId = "gemini-2.5-flash",
            analysisJobId = "job", analysisStatus = NutritionLocalAnalysisScheduler.STATUS_PENDING)
        whenever(meals.getMealById(7)).thenAnswer { stored }
        whenever(meals.updateMeal(any())).thenAnswer { stored = it.getArgument(0); Unit }
        val llm = mock<LlmService>()
        whenever(llm.executeWithModelId(eq("gemini-2.5-flash"), eq(NutritionTasks.analyzeText), any(), any()))
            .thenReturn(AppResult.Failure(AppError.Network(null)))
        val params = mock<WorkerParameters>()
        whenever(params.id).thenReturn(UUID.randomUUID())
        whenever(params.inputData).thenReturn(Data.Builder()
            .putLong(NutritionLocalAnalysisScheduler.KEY_MEAL_ID, 7)
            .putString(NutritionLocalAnalysisScheduler.KEY_JOB_ID, "job").build())
        val foreground = mock<ForegroundUpdater>()
        whenever(foreground.setForegroundAsync(any(), any(), any())).thenReturn(SettableFuture.create<Void>().also { it.set(null) })
        whenever(params.foregroundUpdater).thenReturn(foreground)
        val worker = NutritionLocalAnalysisWorker(RuntimeEnvironment.getApplication(), params, llm, meals, mock(), mock())
        assertEquals(Result.failure(), worker.doWork())
        assertEquals(NutritionLocalAnalysisScheduler.STATUS_FAILED, stored.analysisStatus)
        assertEquals("Two eggs", stored.analysisInputText)
        assertEquals("job", stored.analysisJobId)
        assertNotNull(stored.analysisError)
        assertEquals(Result.success(), worker.doWork())
        verify(llm, times(1)).executeWithModelId(eq("gemini-2.5-flash"), eq(NutritionTasks.analyzeText), any(), any())
        Unit
    }
}
