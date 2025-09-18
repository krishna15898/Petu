package com.example.petu.ui.saved_meals

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.petu.data.local.db.LoggedMealDao
import com.example.petu.data.local.model.LoggedMeal
import com.example.petu.data.local.model.SavedMeal
import com.example.petu.domain.repository.FitbitAuthRepository
import com.example.petu.domain.repository.MealLogger
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SavedMealsViewModel @Inject constructor(
    private val mealLogger: MealLogger,
    private val fitbitAuthRepository: FitbitAuthRepository,
    private val loggedMealDao: LoggedMealDao
) : ViewModel() {

    val savedMeals = mealLogger.getAllSavedMeals()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val _navigationEvent = Channel<Unit>()
    val navigationEvent = _navigationEvent.receiveAsFlow()

    fun logMeal(savedMeal: SavedMeal): String {
        viewModelScope.launch {
            val loggedMeal = LoggedMeal(
                foodName = savedMeal.name,
                nutrients = savedMeal.nutrients,
                timestamp = System.currentTimeMillis(),
                imageFileName = savedMeal.imageUrl
            )
            mealLogger.logMeal(loggedMeal)
            fitbitAuthRepository.logFood(loggedMeal)
            _navigationEvent.send(Unit)
        }
        return savedMeal.name
    }

    fun deleteSavedMeal(savedMeal: SavedMeal) {
        viewModelScope.launch {
            mealLogger.deleteSavedMeal(savedMeal)
        }
    }
}