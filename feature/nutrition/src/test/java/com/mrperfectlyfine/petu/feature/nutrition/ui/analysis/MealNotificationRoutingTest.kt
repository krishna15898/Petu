package com.mrperfectlyfine.petu.feature.nutrition.ui.analysis

import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import com.mrperfectlyfine.petu.feature.nutrition.data.model.LoggedMeal
import com.mrperfectlyfine.petu.feature.nutrition.domain.model.NutrientDetail
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.MealLogger
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.robolectric.RuntimeEnvironment
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class MealNotificationRoutingTest {
    private val store = ViewModelStore()
    private val meal = LoggedMeal(id = 7, foodName = "Two eggs", imageFileName = null,
        timestamp = 0, nutrients = emptyList())

    @After fun close() = store.clear()

    private fun model(saved: LoggedMeal?) = runBlocking {
        val meals = mock<MealLogger>()
        whenever(meals.getMealById(7)).thenReturn(saved)
        AnalysisViewModel(mock(), meals, mock(), mock(), BackupStateGate(RuntimeEnvironment.getApplication()), SavedStateHandle(), mock(), mock(), mock()).also {
            store.put("analysis", it)
            it.loadLoggedMealById(7)
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test fun pendingRunningAndFailedMealsOpenTodayInsteadOfEmptyDetails() = runBlocking {
        for (status in listOf("PENDING", "RUNNING", "FAILED")) {
            val viewModel = model(meal.copy(analysisStatus = status))
            withTimeout(1_000) { viewModel.navigateToTodayEvent.first() }
            assertNull(viewModel.uiState.value.analysisResult)
            assertFalse(viewModel.uiState.value.isLoading)
        }
    }

    @Test fun deletedOrEmptyMealsAlsoReturnToToday() = runBlocking {
        for (saved in listOf(null, meal)) {
            val viewModel = model(saved)
            withTimeout(1_000) { viewModel.navigateToTodayEvent.first() }
            assertNull(viewModel.uiState.value.analysisResult)
        }
    }

    @Test fun tapAfterCompletionUsesCurrentSavedNutrientValues() {
        val nutrients = listOf(NutrientDetail("Calories", 140.0, "kcal"), NutrientDetail("Protein", 12.0, "g"))
        val viewModel = model(meal.copy(nutrients = nutrients))
        assertEquals(nutrients, viewModel.uiState.value.analysisResult?.nutrients)
        assertEquals("Two eggs", viewModel.uiState.value.analysisResult?.foodName)
        assertTrue(viewModel.uiState.value.isEditingLoggedMeal)
        assertEquals(7L, viewModel.uiState.value.mealId)
        assertFalse(viewModel.uiState.value.isLoading)
    }
}
