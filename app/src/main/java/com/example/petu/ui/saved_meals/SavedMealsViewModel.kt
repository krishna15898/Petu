package com.example.petu.ui.saved_meals

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.petu.data.local.model.LoggedMeal
import com.example.petu.data.local.model.SavedMeal
import com.example.petu.domain.repository.MealLogger
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SavedMealsViewModel @Inject constructor(
    private val mealLogger: MealLogger
) : ViewModel() {

    val savedMeals = mealLogger.getAllSavedMeals()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    fun logMeal(savedMeal: SavedMeal): String {
        viewModelScope.launch {
            val loggedMeal = LoggedMeal(
                foodName = savedMeal.name,
                nutrients = savedMeal.nutrients,
                timestamp = System.currentTimeMillis(),
                imageFileName = savedMeal.imageUrl
            )
            mealLogger.logMeal(loggedMeal)
        }
        return savedMeal.name
    }

    fun deleteSavedMeal(savedMeal: SavedMeal) {
        viewModelScope.launch {
            mealLogger.deleteSavedMeal(savedMeal)
        }
    }
}