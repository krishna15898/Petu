package com.mrperfectlyfine.petu.feature.nutrition.ui.analysis

import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.common.LocalDateSource
import com.mrperfectlyfine.petu.core.ai.task.LlmRouter
import com.mrperfectlyfine.petu.core.ai.task.InvalidModelSelectionException
import com.mrperfectlyfine.petu.feature.nutrition.ui.launchNutritionAction
import kotlinx.coroutines.channels.Channel
import com.mrperfectlyfine.petu.feature.nutrition.domain.ai.NutritionTasks
import androidx.lifecycle.ViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.mrperfectlyfine.petu.feature.nutrition.data.model.LoggedMeal
import com.mrperfectlyfine.petu.feature.nutrition.domain.async.NutritionLocalAnalysisScheduler
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.MealLogger
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.NutritionTargetRepository
import com.mrperfectlyfine.petu.feature.nutrition.domain.model.Nutrients
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.*
import java.time.Instant
import java.time.LocalDate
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
    val selectedDate: LocalDate,
    val today: LocalDate,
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
    private val backupStateGate: BackupStateGate,
    localDateSource: LocalDateSource,
    private val savedStateHandle: SavedStateHandle,
    private val mealDeletion: com.mrperfectlyfine.petu.feature.nutrition.domain.service.MealDeletionService,
) : ViewModel() {

    private val _feedbackEvent = Channel<String>(Channel.BUFFERED)
    val feedbackEvent = _feedbackEvent.receiveAsFlow()

    private val initialDay = localDateSource.current.value
    // Keep the user's absolute selection; a new local day only refreshes labels and query bounds.
    private val selectedEpochDay = savedStateHandle.getStateFlow(SELECTED_DATE, initialDay.date.toEpochDay())

    // Rebind for selected date, current day or timezone changes without moving the selection.
    val uiState: StateFlow<DailyAnalysisUiState> =
        combine(selectedEpochDay, localDateSource.current) { epochDay, day ->
            LocalDate.ofEpochDay(epochDay) to day
        }
            .flatMapLatest { (date, day) ->
                combine(
                    mealLogger.getMealsForDate(date, day.zone),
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

                    DailyAnalysisUiState(
                        selectedDate = date,
                        today = day.date,
                        dailyTotals = dailyTotals,
                        mealsForDate = meals,
                        loggedDates = allMeals.mapTo(mutableSetOf()) {
                            Instant.ofEpochMilli(it.timestamp).atZone(day.zone).toLocalDate()
                        },
                        isLoading = false
                    )
                }
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = DailyAnalysisUiState(
                    selectedDate = LocalDate.ofEpochDay(selectedEpochDay.value),
                    today = initialDay.date,
                )
            )

    /**
     * Updates the selected date. This will trigger the flow above to re-calculate the UI state.
     */
    fun selectDate(date: LocalDate) {
        savedStateHandle[SELECTED_DATE] = date.toEpochDay()
    }

    fun deleteMeal(mealId: Long) {
        viewModelScope.launchNutritionAction(backupStateGate, onRecoveryRequired = { _feedbackEvent.send(it) }) {
            mealDeletion.delete(mealId)
        }
    }

    fun retryAnalysis(mealId: Long) {
        viewModelScope.launchNutritionAction(backupStateGate, onRecoveryRequired = { _feedbackEvent.send(it) }) {
            val input = mealLogger.getMealById(mealId) ?: return@launchNutritionAction
            val inputAvailable = !input.analysisEditInstruction.isNullOrBlank() || !input.analysisInputText.isNullOrBlank() || !input.imageFileName.isNullOrBlank()
            if (!inputAvailable || input.analysisModelId.isNullOrBlank()) return@launchNutritionAction
            val task = when { input.analysisEditInstruction != null -> NutritionTasks.editWithAi; input.analysisInputText != null -> NutritionTasks.analyzeText; else -> NutritionTasks.analyzeImage }
            val model = try {
                router.resolve(task)
            } catch (invalid: InvalidModelSelectionException) {
                _feedbackEvent.send(invalid.message ?: "Choose an available AI model in Settings before trying again.")
                return@launchNutritionAction
            }
            backupStateGate.withStableState {
                val meal = mealLogger.getMealById(mealId) ?: return@withStableState
                if (meal.analysisJobId != input.analysisJobId || meal.analysisStatus != NutritionLocalAnalysisScheduler.STATUS_FAILED)
                    return@withStableState
                val jobId = localAnalysisScheduler.newJobId()
                mealLogger.updateMeal(meal.copy(
                    analysisStatus = NutritionLocalAnalysisScheduler.STATUS_PENDING,
                    analysisModelId = model.id, analysisJobId = jobId, analysisError = null,
                ))
                localAnalysisScheduler.enqueue(mealId, jobId)
            }
        }
    }

    private companion object {
        const val SELECTED_DATE = "nutrition_daily_selected_epoch_day"
    }
}
