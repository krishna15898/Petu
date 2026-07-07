package com.example.petu.ui.dashboard

import androidx.lifecycle.viewModelScope
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.domain.repository.MealLogger
import com.example.petu.domain.repository.NutritionTargetRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject
import kotlin.math.roundToInt

data class NutritionSummary(
    val consumedKcal: Int = 0,
    val targetKcal: Int = 2200,
) {
    val percentOfTarget: Int
        get() = if (targetKcal <= 0) 0 else ((consumedKcal * 100) / targetKcal).coerceIn(0, 100)
}

data class DashboardUiState(
    val today: LocalDate = LocalDate.now(),
    val nutrition: NutritionSummary = NutritionSummary(),
)

sealed interface DashboardEffect

@HiltViewModel
class DashboardViewModel @Inject constructor(
    mealLogger: MealLogger,
    targetRepository: NutritionTargetRepository,
) : PetuViewModel<DashboardUiState, DashboardEffect>(DashboardUiState()) {

    init {
        viewModelScope.launch {
            combine(
                mealLogger.getMealsForDate(LocalDate.now()),
                targetRepository.getAllTargets(),
            ) { meals, targets ->
                val consumed = meals.sumOf { meal ->
                    meal.nutrients.find { it.name.equals("calories", ignoreCase = true) }?.amount ?: 0.0
                }
                val target = targets.find { it.name.equals("calories", ignoreCase = true) }?.targetAmount ?: 2200.0
                NutritionSummary(consumedKcal = consumed.roundToInt(), targetKcal = target.roundToInt())
            }.collect { summary -> setState { copy(nutrition = summary) } }
        }
    }
}
