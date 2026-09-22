package com.example.petu.feature.nutrition.ui.analysis

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.petu.feature.nutrition.data.model.LoggedMeal
import com.example.petu.feature.nutrition.data.model.MealAnalysisStatus
import com.example.petu.feature.nutrition.domain.analysis.NutritionAnalysisScheduler
import com.example.petu.feature.nutrition.domain.repository.MealLogger
import com.example.petu.feature.nutrition.domain.repository.NutritionTargetRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import java.time.LocalDate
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
    // Changed to LocalDate for type safety
    val selectedDate: LocalDate = LocalDate.now(),
    val dailyTotals: DailyTotals = DailyTotals(),
    val mealsForDate: List<LoggedMeal> = emptyList(),
    val isLoading: Boolean = true
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class DailyAnalysisViewModel @Inject constructor(
    private val mealLogger: MealLogger,
    private val targetRepository: NutritionTargetRepository,
    private val analysisScheduler: NutritionAnalysisScheduler,
) : ViewModel() {

    // The StateFlow now holds a LocalDate object, which is a much cleaner approach.
    private val _selectedDate = MutableStateFlow(LocalDate.now())

    // The logic is refactored to be simpler and more reactive.
    // It triggers a new database query whenever the selectedDate changes.
    val uiState: StateFlow<DailyAnalysisUiState> =
        _selectedDate.flatMapLatest { date ->
            // Combine the flow of meals for the selected date with the flow of targets.
            combine(
                mealLogger.getMealsForDate(date), // This now correctly calls the updated method
                targetRepository.getAllTargets()
            ) { meals, targets ->
                val targetMap = targets.associate { it.name.lowercase() to it.targetAmount.toFloat() }

                var totalCalories = 0f
                var totalCarbs = 0f
                var totalProtein = 0f
                var totalFats = 0f

                meals
                    .filter { it.analysisStatus == MealAnalysisStatus.COMPLETE }
                    .forEach { meal ->
                    meal.nutrients.forEach { nutrient ->
                        when (nutrient.name.lowercase()) {
                            "calories" -> totalCalories += nutrient.amount.toFloat()
                            "carbohydrates" -> totalCarbs += nutrient.amount.toFloat()
                            "protein" -> totalProtein += nutrient.amount.toFloat()
                            "fat" -> totalFats += nutrient.amount.toFloat()
                        }
                    }
                }

                val dailyTotals = DailyTotals(
                    calories = totalCalories to (targetMap["calories"] ?: 2000f),
                    carbs = totalCarbs to (targetMap["carbohydrates"] ?: 300f),
                    protein = totalProtein to (targetMap["protein"] ?: 50f),
                    fats = totalFats to (targetMap["fat"] ?: 70f)
                )

                // The final UI state is created with all the calculated data.
                DailyAnalysisUiState(
                    selectedDate = date,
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

    /**
     * Updates the selected date. This will trigger the flow above to re-calculate the UI state.
     */
    fun selectDate(date: LocalDate) {
        _selectedDate.value = date
    }

    fun retryAnalysis(mealId: Long) {
        viewModelScope.launch {
            val meal = mealLogger.getMealById(mealId) ?: return@launch
            if (meal.analysisStatus != MealAnalysisStatus.FAILED || meal.analysisInputText.isNullOrBlank()) return@launch
            mealLogger.updateMeal(
                meal.copy(
                    analysisStatus = MealAnalysisStatus.PENDING,
                    analysisError = null,
                ),
            )
            analysisScheduler.retry(mealId)
        }
    }
}