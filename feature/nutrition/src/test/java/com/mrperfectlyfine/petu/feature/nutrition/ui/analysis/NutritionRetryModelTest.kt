package com.mrperfectlyfine.petu.feature.nutrition.ui.analysis

import android.os.Looper
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.SavedStateHandle
import com.mrperfectlyfine.petu.core.ai.task.InvalidModelSelectionException
import com.mrperfectlyfine.petu.core.ai.task.LlmRouter
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.common.LocalDateSource
import com.mrperfectlyfine.petu.core.common.LocalDay
import com.mrperfectlyfine.petu.feature.nutrition.data.model.LoggedMeal
import com.mrperfectlyfine.petu.feature.nutrition.domain.ai.NutritionTasks
import com.mrperfectlyfine.petu.feature.nutrition.domain.async.NutritionLocalAnalysisScheduler
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.MealLogger
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class NutritionRetryModelTest {
    private val store = ViewModelStore()
    @After fun close() = store.clear()

    @Test fun unknownModelRetryPreservesFailedInputAndGenerationWithoutEnqueue() = runBlocking {
        val meal = LoggedMeal(id = 7, foodName = "Eggs", imageFileName = null, timestamp = 0,
            nutrients = emptyList(), analysisStatus = NutritionLocalAnalysisScheduler.STATUS_FAILED,
            analysisInputText = "Two eggs", analysisModelId = "restored-unknown-model", analysisJobId = "failed-job")
        val meals = mock<MealLogger>()
        whenever(meals.getMealById(7)).thenReturn(meal)
        val scheduler = mock<NutritionLocalAnalysisScheduler>()
        val router = mock<LlmRouter>()
        whenever(router.resolve(NutritionTasks.analyzeText)).thenThrow(InvalidModelSelectionException())
        val dates = mock<LocalDateSource>()
        whenever(dates.current).thenReturn(MutableStateFlow(LocalDay(LocalDate.of(2026, 10, 9), ZoneId.of("UTC"))))
        val model = DailyAnalysisViewModel(meals, mock(), scheduler, router, BackupStateGate(RuntimeEnvironment.getApplication()), dates, SavedStateHandle(), mock())
        store.put("daily", model)
        model.retryAnalysis(7)
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(withTimeout(1_000) { model.feedbackEvent.first() }.contains("Settings"))
        verify(meals, never()).updateMeal(any())
        verifyNoInteractions(scheduler)
        assertEquals("failed-job", meals.getMealById(7)?.analysisJobId)
        assertEquals("Two eggs", meals.getMealById(7)?.analysisInputText)
        Unit
    }
    @Test fun deletingRunningMealInvalidatesRowBeforeCancellingItsGeneration() = runBlocking {
        val meal = LoggedMeal(id = 7, foodName = "Synthetic meal", imageFileName = null, timestamp = 0,
            nutrients = emptyList(), analysisStatus = "RUNNING", analysisJobId = "synthetic-job", googleHealthLogName = "users/test-user/dataTypes/nutrition-log/dataPoints/77")
        val meals = mock<MealLogger>()
        whenever(meals.getMealById(7)).thenReturn(meal)
        val scheduler = mock<NutritionLocalAnalysisScheduler>()
        val dates = mock<LocalDateSource>()
        whenever(dates.current).thenReturn(MutableStateFlow(LocalDay(LocalDate.of(2026, 10, 9), ZoneId.of("UTC"))))
        val gate = BackupStateGate(RuntimeEnvironment.getApplication())
        val remote = mock<com.mrperfectlyfine.petu.feature.nutrition.domain.async.GoogleHealthMealDeletionScheduler>()
        val deletion = com.mrperfectlyfine.petu.feature.nutrition.domain.service.MealDeletionService(meals, gate, scheduler, remote)
        val model = DailyAnalysisViewModel(meals, mock(), scheduler, mock(), gate, dates, SavedStateHandle(), deletion)
        store.put("daily", model)
        model.deleteMeal(7)
        shadowOf(Looper.getMainLooper()).idle()
        inOrder(meals, scheduler, remote) {
            verify(meals).deleteMealById(7)
            verify(scheduler).cancel(7, "synthetic-job")
            verify(remote).enqueue("users/test-user/dataTypes/nutrition-log/dataPoints/77")
        }
    }

}
