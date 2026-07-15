package com.example.petu.ui.saved_meals

import androidx.lifecycle.viewModelScope
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.data.local.db.LoggedMealDao
import com.example.petu.data.local.model.LoggedMeal
import com.example.petu.data.local.model.SavedMeal
import com.example.petu.domain.repository.MealLogger
import com.example.petu.domain.service.FitbitLogService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SavedMealsUiState(val savedMeals: List<SavedMeal> = emptyList())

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
}