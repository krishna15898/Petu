package com.mrperfectlyfine.petu.feature.nutrition.ui.nutrition

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mrperfectlyfine.petu.core.common.LocalDateSource
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.MealLogger
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.NutritionTargetRepository
import com.mrperfectlyfine.petu.feature.nutrition.domain.model.Nutrients
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.roundToInt

data class DailyNutrient(val label: String, val consumed: Int, val target: Int?)

data class NutritionSummary(
    val consumedKcal: Int = 0,
    val targetKcal: Int = Nutrients.defaultDailyTargets.getValue("Calories").roundToInt(),
    val hasPositiveIntake: Boolean = consumedKcal > 0,
    val isZeroGoal: Boolean = targetKcal == 0,
    val nutrients: List<DailyNutrient> = emptyList(),
) {
    val percentOfTarget: Int
        get() = if (targetKcal > 0) {
            ((consumedKcal * 100) / targetKcal).coerceIn(0, 100)
        } else if (isZeroGoal) {
            (calorieProgressFraction(consumedKcal.toFloat(), targetKcal.toFloat(), hasPositiveIntake) * 100).toInt()
        } else 0
}

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class NutritionDashboardViewModel @Inject constructor(
    mealLogger: MealLogger,
    targetRepository: NutritionTargetRepository,
    localDateSource: LocalDateSource,
) : ViewModel() {

    private val _summary = MutableStateFlow(NutritionSummary())
    val summary = _summary.asStateFlow()

    init {
        viewModelScope.launch {
            combine(
                localDateSource.current.flatMapLatest { day ->
                    mealLogger.getMealsForDate(day.date, day.zone)
                },
                targetRepository.getAllTargets(),
            ) { meals, targets ->
                val consumed = meals.sumOf { meal ->
                    meal.nutrients.find { it.name.equals("calories", ignoreCase = true) }?.amount ?: 0.0
                }
                val target = targets.find { it.name.equals("calories", ignoreCase = true) }?.targetAmount
                    ?: Nutrients.defaultDailyTargets.getValue("Calories")
                NutritionSummary(
                    consumedKcal = consumed.roundToInt(),
                    targetKcal = target.roundToInt(),
                    hasPositiveIntake = consumed > 0.0,
                    isZeroGoal = target == 0.0,
                    nutrients = listOf("Protein", "Carbohydrates", "Fat", "Fiber", "Sugar").map { name ->
                        val amount = meals.sumOf { meal ->
                            meal.nutrients.firstOrNull { it.name.equals(name, ignoreCase = true) }?.amount ?: 0.0
                        }
                        val goal = targets.firstOrNull { it.name.equals(name, ignoreCase = true) }?.targetAmount
                            ?: Nutrients.defaultDailyTargets[name]
                        DailyNutrient(if (name == "Carbohydrates") "Carbs" else name, amount.roundToInt(), goal?.roundToInt())
                    },
                )
            }.collect { summary -> _summary.value = summary }
        }
    }
}
