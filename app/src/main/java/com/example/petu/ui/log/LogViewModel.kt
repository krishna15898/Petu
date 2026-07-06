package com.example.petu.ui.log

import androidx.lifecycle.viewModelScope
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.data.local.model.LoggedMeal
import com.example.petu.domain.repository.MealLogger
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

data class LogUiState(val loggedMeals: List<LoggedMeal> = emptyList())

sealed interface LogEffect

@HiltViewModel
class LogViewModel @Inject constructor(
    // Hilt will provide the RoomMealLoggerImpl here
    mealLogger: MealLogger
) : PetuViewModel<LogUiState, LogEffect>(LogUiState()) {

    init {
        viewModelScope.launch {
            mealLogger.getAllMeals().collect { meals -> setState { copy(loggedMeals = meals) } }
        }
    }
}