package com.example.nutritrack.ui.log

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.nutritrack.data.local.model.LoggedMeal
import com.example.nutritrack.domain.repository.MealLogger
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class LogViewModel @Inject constructor(
    // Hilt will provide the RoomMealLoggerImpl here
    mealLogger: MealLogger
) : ViewModel() {

    // This converts the Flow from the database into a StateFlow
    // that the UI can safely collect.
    val loggedMeals: StateFlow<List<LoggedMeal>> = mealLogger.getAllMeals()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = emptyList()
        )
}