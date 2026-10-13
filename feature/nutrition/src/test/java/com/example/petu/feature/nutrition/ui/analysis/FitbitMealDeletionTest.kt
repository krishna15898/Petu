package com.example.petu.feature.nutrition.ui.analysis

import com.example.petu.core.backup.BackupStateGate
import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import com.example.petu.core.integrations.fitbit.FitbitAuthRepository
import com.example.petu.feature.nutrition.data.model.LoggedMeal
import com.example.petu.feature.nutrition.domain.model.NutrientDetail
import com.example.petu.feature.nutrition.domain.repository.MealLogger
import com.example.petu.feature.nutrition.domain.service.FitbitLogService
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.*
import org.robolectric.RuntimeEnvironment
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class FitbitMealDeletionTest {
    private val store = ViewModelStore()
    private val meals = mock<MealLogger>()
    private val scheduler = mock<com.example.petu.feature.nutrition.domain.async.NutritionLocalAnalysisScheduler>()
    private val auth = mock<FitbitAuthRepository>()
    private val meal = LoggedMeal(id = 9, foodName = "Eggs", imageFileName = null,
        timestamp = 0, nutrients = listOf(NutrientDetail("Calories", 140.0, "kcal")), fitbitLogId = 7)

    @After fun close() = store.clear()

    private suspend fun model(saved: LoggedMeal = meal): AnalysisViewModel {
        whenever(meals.getMealById(9)).thenReturn(saved)
        return AnalysisViewModel(mock(), meals, mock(), FitbitLogService(auth, meals, mock()), BackupStateGate(RuntimeEnvironment.getApplication()), SavedStateHandle(), scheduler).also {
            store.put("analysis", it)
            it.loadLoggedMealById(9)
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test fun failedRemoteDeletionKeepsTheMealUntilAnotherExplicitDelete() = runBlocking {
        whenever(auth.getAccessToken()).thenReturn("synthetic-token")
        whenever(auth.deleteFoodLog(7)).thenReturn(Result.failure(IllegalStateException("offline")))
        val viewModel = model()
        viewModel.deleteMeal()
        shadowOf(Looper.getMainLooper()).idle()
        verify(meals, never()).deleteMealById(9)
        verifyNoInteractions(scheduler)
        verify(auth, times(1)).deleteFoodLog(7)
        assertTrue(viewModel.uiState.value.error.orEmpty().contains("kept on this device"))
        assertEquals(meal.fitbitLogId, meals.getMealById(9)?.fitbitLogId)
        whenever(auth.deleteFoodLog(7)).thenReturn(Result.success(Unit))
        viewModel.deleteMeal()
        shadowOf(Looper.getMainLooper()).idle()
        verify(auth, times(2)).deleteFoodLog(7)
        verify(meals, times(1)).deleteMealById(9)
        Unit
    }

    @Test fun missingConnectionKeepsSyncedMealForReconnectAndExplicitDelete() = runBlocking {
        whenever(auth.getAccessToken()).thenReturn(null)
        val viewModel = model()
        viewModel.deleteMeal()
        shadowOf(Looper.getMainLooper()).idle()
        verify(meals, never()).deleteMealById(9)
        verifyNoInteractions(scheduler)
        verify(auth, never()).deleteFoodLog(any())
        assertNotNull(viewModel.uiState.value.error)
    }

    @Test fun unlinkedMealCanBeDeletedWithoutAConnection() = runBlocking {
        val viewModel = model(meal.copy(fitbitLogId = null))
        viewModel.deleteMeal()
        shadowOf(Looper.getMainLooper()).idle()
        verify(meals, times(1)).deleteMealById(9)
        verify(auth, never()).deleteFoodLog(any())
        inOrder(meals, scheduler) {
            verify(meals).deleteMealById(9)
            verify(scheduler).cancel(9, null)
        }
        Unit
    }
}
