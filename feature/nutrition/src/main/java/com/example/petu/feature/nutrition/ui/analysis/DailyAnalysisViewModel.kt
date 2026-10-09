package com.example.petu.feature.nutrition.ui.analysis

import com.example.petu.core.ai.task.LlmRouter
import com.example.petu.feature.nutrition.domain.ai.NutritionTasks
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.petu.feature.nutrition.data.model.LoggedMeal
import com.example.petu.feature.nutrition.domain.async.NutritionLocalAnalysisScheduler
import com.example.petu.feature.nutrition.domain.repository.MealLogger
import com.example.petu.feature.nutrition.domain.repository.NutritionTargetRepository
import com.example.petu.feature.nutrition.domain.model.Nutrients
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

// Data class to hold the calculated daily summary
data class DailyTotals(
    val calories: Pair<Float, Float> = 0f to Nutrients.defaultDailyTargets.getValue("Calories").toFloat(),
    val carbs: Pair<Float, Float> = 0f to Nutrients.defaultDailyTargets.getValue("Carbohydrates").toFloat(),
    val protein: Pair<Float, Float> = 0f to Nutrients.defaultDailyTargets.getValue("Protein").toFloat(),
    val fats: Pair<Float, Float> = 0f to Nutrients.defaultDailyTargets.getValue("Fat").toFloat(),
)

// Main UI state for the screen
data class DailyAnalysisUiState(
    // Changed to LocalDate for type safety
    val selectedDate: LocalDate = LocalDate.now(),
    val dailyTotals: DailyTotals = DailyTotals(),
    val mealsForDate: List<LoggedMeal> = emptyList(),
    val loggedDates: Set<LocalDate> = emptySet(),
    val isLoading: Boolean = true
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class DailyAnalysisViewModel @Inject constructor(
    private val mealLogger: MealLogger,
    private val targetRepository: NutritionTargetRepository,
    private val localAnalysisScheduler: NutritionLocalAnalysisScheduler,
    private val router: LlmRouter,
) : ViewModel() {

    // The StateFlow now holds a LocalDate object, which is a much cleaner approach.
    private val _selectedDate = MutableStateFlow(LocalDate.now())

    // The logic is refactored to be simpler and more reactive.
    // It triggers a new database query whenever the selectedDate changes.
    val uiState: StateFlow<DailyAnalysisUiState> =
        _selectedDate.flatMapLatest { date ->
            // Combine the flow of meals for the selected date with the flow of targets.
            combine(
                mealLogger.getMealsForDate(date),
                targetRepository.getAllTargets(),
                mealLogger.getAllMeals(),
            ) { meals, targets, allMeals ->
                val targetMap = targets.associate { it.name.lowercase() to it.targetAmount.toFloat() }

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

                val dailyTotals = DailyTotals(
                    calories = totalCalories to (targetMap["calories"] ?: Nutrients.defaultDailyTargets.getValue("Calories").toFloat()),
                    carbs = totalCarbs to (targetMap["carbohydrates"] ?: Nutrients.defaultDailyTargets.getValue("Carbohydrates").toFloat()),
                    protein = totalProtein to (targetMap["protein"] ?: Nutrients.defaultDailyTargets.getValue("Protein").toFloat()),
                    fats = totalFats to (targetMap["fat"] ?: Nutrients.defaultDailyTargets.getValue("Fat").toFloat()),
                )

                // The final UI state is created with all the calculated data.
                val zone = ZoneId.systemDefault()
                DailyAnalysisUiState(
                    selectedDate = date,
                    dailyTotals = dailyTotals,
                    mealsForDate = meals,
                    loggedDates = allMeals.mapTo(mutableSetOf()) {
                        Instant.ofEpochMilli(it.timestamp).atZone(zone).toLocalDate()
                    },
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

    fun deleteMeal(mealId: Long) {
        viewModelScope.launch {
            val meal = mealLogger.getMealById(mealId) ?: return@launch
            localAnalysisScheduler.cancel(mealId, meal.analysisJobId)
            mealLogger.deleteMealById(mealId)
        }
    }

    fun retryAnalysis(mealId: Long) {
        viewModelScope.launch {
            val meal = mealLogger.getMealById(mealId) ?: return@launch
            val inputAvailable = !meal.analysisInputText.isNullOrBlank() || !meal.imageFileName.isNullOrBlank()
            if (!inputAvailable || meal.analysisModelId.isNullOrBlank()) return@launch
            val task = if (meal.imageFileName.isNullOrBlank()) NutritionTasks.analyzeText else NutritionTasks.analyzeImage
            val model = router.resolve(task)
            val jobId = localAnalysisScheduler.newJobId()
            mealLogger.updateMeal(
                meal.copy(
                    analysisStatus = NutritionLocalAnalysisScheduler.STATUS_PENDING,
                    analysisModelId = model.id,
                    analysisJobId = jobId,
                    analysisError = null,
                ),
            )
            localAnalysisScheduler.enqueue(mealId, jobId)
        }
    }
}
