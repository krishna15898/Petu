package com.example.petu.feature.nutrition.ui.saved_meals

import androidx.lifecycle.viewModelScope
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.feature.nutrition.data.db.LoggedMealDao
import com.example.petu.feature.nutrition.data.model.LoggedMeal
import com.example.petu.feature.nutrition.data.model.SavedMeal
import com.example.petu.feature.nutrition.domain.repository.MealLogger
import com.example.petu.feature.nutrition.domain.service.FitbitLogService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SavedMealsUiState(
    val savedMeals: List<SavedMeal> = emptyList(),
    val selectedIds: Set<Int> = emptySet(),
) {
    val isSelectionMode: Boolean get() = selectedIds.isNotEmpty()
}

sealed interface SavedMealsEffect {
    data object NavigateToLog : SavedMealsEffect
}

@HiltViewModel
class SavedMealsViewModel @Inject constructor(
    private val mealLogger: MealLogger,
    private val fitbitLogService: FitbitLogService,
    private val loggedMealDao: LoggedMealDao
) : PetuViewModel<SavedMealsUiState, SavedMealsEffect>(SavedMealsUiState()) {

    init {
        viewModelScope.launch {
            mealLogger.getAllSavedMeals().collect { meals -> setState { copy(savedMeals = meals) } }
        }
    }

    fun logMeal(savedMeal: SavedMeal): String {
        viewModelScope.launch {
            val loggedMeal = LoggedMeal(
                foodName = savedMeal.name,
                nutrients = savedMeal.nutrients,
                timestamp = System.currentTimeMillis(),
                imageFileName = savedMeal.imageUrl
            )
            val insertedId = mealLogger.logMeal(loggedMeal)
            fitbitLogService.logMealToFitbitIfConnected(loggedMeal.copy(id = insertedId))
            sendEffect(SavedMealsEffect.NavigateToLog)
        }
        return savedMeal.name
    }

    fun deleteSavedMeal(savedMeal: SavedMeal) {
        viewModelScope.launch {
            mealLogger.deleteSavedMeal(savedMeal)
        }
    }

    fun onSelectionStarted(mealId: Int) = setState { copy(selectedIds = selectedIds + mealId) }
    fun onSelectionToggled(mealId: Int) = setState {
        copy(selectedIds = if (mealId in selectedIds) selectedIds - mealId else selectedIds + mealId)
    }
    fun onSelectionCleared() = setState { copy(selectedIds = emptySet()) }

    fun deleteSelectedMeals() {
        val current = state.value
        val toDelete = current.savedMeals.filter { it.id in current.selectedIds }
        viewModelScope.launch {
            toDelete.forEach { mealLogger.deleteSavedMeal(it) }
        }
        setState { copy(selectedIds = emptySet()) }
    }
}