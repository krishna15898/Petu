package com.example.nutritrack.ui.analysis

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.nutritrack.data.local.model.LoggedMeal
import com.example.nutritrack.domain.repository.MealLogger
import com.example.nutritrack.domain.repository.NutritionTargetRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import java.util.*
import javax.inject.Inject

// Data class to hold the calculated daily summary
data class DailyTotals(
    val calories: Pair<Float, Float> = 0f to 2000f, // Consumed to Target
    val carbs: Pair<Float, Float> = 0f to 300f,
    val protein: Pair<Float, Float> = 0f to 50f,
    val fats: Pair<Float, Float> = 0f to 70f
)

// Main UI state for the screen
data class DailyAnalysisUiState(
    val selectedDate: Long = System.currentTimeMillis(),
    val dailyTotals: DailyTotals = DailyTotals(),
    val mealsForDate: List<LoggedMeal> = emptyList(),
    val isLoading: Boolean = true
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class DailyAnalysisViewModel @Inject constructor(
    private val mealLogger: MealLogger,
    private val targetRepository: NutritionTargetRepository
) : ViewModel() {

    private val _selectedDate = MutableStateFlow(System.currentTimeMillis())

    // Combine the flows of targets, all meals, and the selected date to produce the final UI state
    val uiState: StateFlow<DailyAnalysisUiState> =
        combine(
            targetRepository.getAllTargets(),
            _selectedDate
        ) { targets, date ->
            // Create a map of nutrient targets for quick lookup
            val targetMap = targets.associate { it.name.lowercase() to it.targetAmount.toFloat() }

            // Set the start and end of the selected day
            val calendar = Calendar.getInstance().apply { timeInMillis = date }
            calendar.set(Calendar.HOUR_OF_DAY, 0)
            calendar.set(Calendar.MINUTE, 0)
            calendar.set(Calendar.SECOND, 0)
            val startTime = calendar.timeInMillis
            calendar.add(Calendar.DAY_OF_YEAR, 1)
            val endTime = calendar.timeInMillis - 1

            Pair(targetMap, mealLogger.getMealsForDate(startTime, endTime))
        }.flatMapLatest { (targetMap, mealsFlow) ->
            mealsFlow.map { meals ->
                // Calculate the daily totals from the list of meals
                var totalCalories = 0f
                var totalCarbs = 0f
                var totalProtein = 0f
                var totalFats = 0f

                meals.forEach { meal ->
                    meal.nutrients.forEach { nutrient ->
                        when (nutrient.name.lowercase()) {
                            "calories" -> totalCalories += nutrient.amount.toFloat()
                            "carbohydrates" -> totalCarbs += nutrient.amount.toFloat()
                            "protein" -> totalProtein += nutrient.amount.toFloat()
                            "fat" -> totalFats += nutrient.amount.toFloat()
                        }
                    }
                }

                // Create the final totals object, using defaults if targets aren't set
                val dailyTotals = DailyTotals(
                    calories = totalCalories to (targetMap["calories"] ?: 2000f),
                    carbs = totalCarbs to (targetMap["carbohydrates"] ?: 300f),
                    protein = totalProtein to (targetMap["protein"] ?: 50f),
                    fats = totalFats to (targetMap["fat"] ?: 70f)
                )

                DailyAnalysisUiState(
                    selectedDate = _selectedDate.value,
                    dailyTotals = dailyTotals,
                    mealsForDate = meals,
                    isLoading = false
                )
            }
        }.stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = DailyAnalysisUiState()
        )

    fun selectDate(dateMillis: Long) {
        _selectedDate.value = dateMillis
    }
}