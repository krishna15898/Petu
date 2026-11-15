package com.mrperfectlyfine.petu.feature.nutrition.ui.analysis

import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.feature.nutrition.data.dto.ParsedNutritionResponse
import com.mrperfectlyfine.petu.feature.nutrition.data.model.LoggedMeal
import com.mrperfectlyfine.petu.feature.nutrition.data.model.SavedMeal
import com.mrperfectlyfine.petu.feature.nutrition.domain.model.NutrientDetail
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.MealLogger
import com.mrperfectlyfine.petu.feature.nutrition.domain.service.GoogleHealthLogService
import java.util.Calendar
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class AnalysisDateDraftTest {
    private val store = ViewModelStore()
    private val meals = mock<MealLogger>()
    private val fitbit = mock<GoogleHealthLogService>()
    private var modelNumber = 0
    private val timestamp = Calendar.getInstance().apply {
        set(2026, Calendar.OCTOBER, 9, 14, 23, 45)
        set(Calendar.MILLISECOND, 789)
    }.timeInMillis
    private val meal = LoggedMeal(
        id = 7, foodName = "Rice bowl", imageFileName = null, timestamp = timestamp,
        nutrients = listOf(NutrientDetail("Calories", 420.5, "kcal")),
    )

    @Before fun disconnectedGoogleHealth() = runBlocking {
        whenever(fitbit.isConnected()).thenReturn(false)
        Unit
    }

    @After fun close() = store.clear()

    private fun model(state: SavedStateHandle, mealId: Long = meal.id): AnalysisViewModel =
        AnalysisViewModel(mock(), meals, mock(), fitbit,
            BackupStateGate(RuntimeEnvironment.getApplication()), state, mock(), mock(), mock()).also {
            store.put("analysis-${++modelNumber}", it)
            it.loadLoggedMealById(mealId)
            shadowOf(Looper.getMainLooper()).idle()
        }

    private fun restored(state: SavedStateHandle) =
        SavedStateHandle(state.keys().associateWith { state.get<Any?>(it) })

    @Test fun recreationRetainsPickedDateWithoutSavingUntilExplicitUpdate() = runBlocking {
        whenever(meals.getMealById(meal.id)).thenReturn(meal)
        val state = SavedStateHandle()
        val original = model(state)
        original.setSelectedDate(2026, Calendar.OCTOBER, 6)
        val picked = Calendar.getInstance().apply {
            timeInMillis = timestamp
            set(2026, Calendar.OCTOBER, 6)
        }.timeInMillis
        assertEquals(picked, original.uiState.value.selectedDate)

        val saved = restored(state)
        store.clear()
        val recreated = model(saved)
        assertEquals(picked, recreated.uiState.value.selectedDate)
        assertEquals(timestamp, recreated.uiState.value.timestamp)
        verify(meals, never()).updateMeal(any())
        verify(meals, never()).logMeal(any())
        verify(fitbit, never()).logMealToGoogleHealthIfConnected(any(), eq(false))

        recreated.updateMeal(ParsedNutritionResponse(meal.foodName, meal.nutrients))
        shadowOf(Looper.getMainLooper()).idle()
        val updated = meal.copy(timestamp = picked)
        verify(meals, times(1)).updateMeal(updated)
        verify(fitbit, times(1)).logMealToGoogleHealthIfConnected(updated, false)
        verify(meals, never()).logMeal(any())
        Unit
    }

    @Test fun sameEntryReloadKeepsDateButDifferentMealFavouriteAndNewEntryDoNotInheritIt() = runBlocking {
        val other = meal.copy(id = 8, foodName = "Eggs", timestamp = timestamp + 86_400_000)
        whenever(meals.getMealById(meal.id)).thenReturn(meal)
        whenever(meals.getMealById(other.id)).thenReturn(other)
        whenever(meals.getSavedMealById(3)).thenReturn(SavedMeal(
            id = 3, name = "Rice favourite", imageUrl = null, nutrients = meal.nutrients,
            calories = 420.5, protein = 0.0, carbs = 0.0, fat = 0.0,
        ))
        val state = SavedStateHandle()
        val viewModel = model(state)
        viewModel.setSelectedDate(2026, Calendar.OCTOBER, 6)
        val picked = viewModel.uiState.value.selectedDate
        viewModel.loadLoggedMealById(meal.id)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(picked, viewModel.uiState.value.selectedDate)
        val pickedEntry = restored(state)

        viewModel.loadLoggedMealById(other.id)
        shadowOf(Looper.getMainLooper()).idle()
        assertNull(viewModel.uiState.value.selectedDate)
        assertEquals(other.id, viewModel.uiState.value.mealId)
        assertEquals(other.timestamp, viewModel.uiState.value.timestamp)
        viewModel.setSelectedDate(2026, Calendar.OCTOBER, 5)
        viewModel.loadSavedMealById(3)
        shadowOf(Looper.getMainLooper()).idle()
        assertNull(viewModel.uiState.value.selectedDate)

        assertNull(model(SavedStateHandle()).uiState.value.selectedDate)
        // A restored entry explicitly redirected to a different item also clears its date.
        val differentEntry = model(pickedEntry, other.id)
        assertNull(differentEntry.uiState.value.selectedDate)
        verify(meals, never()).updateMeal(any())
        verify(meals, never()).logMeal(any())
        Unit
    }
}
