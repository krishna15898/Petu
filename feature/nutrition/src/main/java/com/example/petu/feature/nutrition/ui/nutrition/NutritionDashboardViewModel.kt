package com.example.petu.feature.nutrition.ui.nutrition

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.petu.feature.nutrition.domain.repository.MealLogger
import com.example.petu.feature.nutrition.domain.repository.NutritionTargetRepository
import com.example.petu.feature.nutrition.domain.model.Nutrients
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject
import kotlin.math.roundToInt

data class NutritionSummary(
    val consumedKcal: Int = 0,
    val targetKcal: Int = Nutrients.defaultDailyTargets.getValue("Calories").roundToInt(),
) {
    val percentOfTarget: Int
        get() = if (targetKcal <= 0) 0 else ((consumedKcal * 100) / targetKcal).coerceIn(0, 100)
}

@HiltViewModel
class NutritionDashboardViewModel @Inject constructor(
    mealLogger: MealLogger,
    targetRepository: NutritionTargetRepository,
) : ViewModel() {

    private val _summary = MutableStateFlow(NutritionSummary())
    val summary = _summary.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                mealLogger.getMealsForDate(LocalDate.now()),
                targetRepository.getAllTargets(),
            ) { meals, targets ->
                val consumed = meals.sumOf { meal ->
                    meal.nutrients.find { it.name.equals("calories", ignoreCase = true) }?.amount ?: 0.0
                }
                val target = targets.find { it.name.equals("calories", ignoreCase = true) }?.targetAmount
                    ?: Nutrients.defaultDailyTargets.getValue("Calories")
                NutritionSummary(consumedKcal = consumed.roundToInt(), targetKcal = target.roundToInt())
            }.collect { summary -> _summary.value = summary }
        }
    }
}
