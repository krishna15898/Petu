package com.mrperfectlyfine.petu.feature.nutrition.ui.nutrition

import android.os.Looper
import androidx.lifecycle.ViewModelStore
import com.mrperfectlyfine.petu.core.common.LocalDateSource
import com.mrperfectlyfine.petu.core.common.LocalDay
import com.mrperfectlyfine.petu.feature.nutrition.data.model.LoggedMeal
import com.mrperfectlyfine.petu.feature.nutrition.data.model.NutritionTarget
import com.mrperfectlyfine.petu.feature.nutrition.domain.model.NutrientDetail
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.MealLogger
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.NutritionTargetRepository
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class NutritionProgressTest {
    @Test fun `zero calorie goal fills only when intake is positive`() {
        assertEquals(1f, calorieProgressFraction(650.25f, 0f), 0f)
        assertEquals(1f, calorieProgressFraction(0.25f, 0f), 0f)
        assertEquals(0f, calorieProgressFraction(0f, 0f), 0f)
        assertEquals(0f, calorieProgressFraction(-1f, 0f), 0f)
    }

    @Test fun `positive calorie goals retain proportional and capped progress`() {
        assertEquals(650.25f / 2300f, calorieProgressFraction(650.25f, 2300f), 0.000001f)
        assertEquals(0f, calorieProgressFraction(0f, 2300f), 0f)
        assertEquals(1f, calorieProgressFraction(2300f, 2300f), 0f)
        assertEquals(1f, calorieProgressFraction(2800f, 2300f), 0f)
    }

    @Test fun `invalid calorie values never produce a filled or nonfinite bar`() {
        assertEquals(0f, calorieProgressFraction(650f, -1f), 0f)
        assertEquals(0f, calorieProgressFraction(650f, Float.NaN), 0f)
        assertEquals(0f, calorieProgressFraction(650f, Float.POSITIVE_INFINITY), 0f)
        assertEquals(0f, calorieProgressFraction(Float.NaN, 0f), 0f)
        assertEquals(0f, calorieProgressFraction(Float.POSITIVE_INFINITY, 0f), 0f)
    }

    @Test fun `dashboard opts into zero calorie goal fill and retains positive goal percentages`() {
        assertEquals(100, NutritionSummary(650, 0).percentOfTarget)
        assertEquals(100, NutritionSummary(0, 0, hasPositiveIntake = true).percentOfTarget)
        assertEquals(0, NutritionSummary(0, 0).percentOfTarget)
        assertEquals(0, NutritionSummary(650, -1).percentOfTarget)
        assertEquals(0, NutritionSummary(0, 0, hasPositiveIntake = true, isZeroGoal = false).percentOfTarget)
        assertEquals(28, NutritionSummary(650, 2300).percentOfTarget)
        assertEquals(100, NutritionSummary(2800, 2300).percentOfTarget)
    }

    @Test fun `dashboard retains fractional intake for zero goal after rounding its display`() = runBlocking {
        val day = LocalDay(LocalDate.of(2026, 10, 10), ZoneId.of("UTC"))
        val meals = MutableStateFlow(listOf(LoggedMeal(
            id = 1, foodName = "Fractional calories", imageFileName = null,
            timestamp = day.date.atStartOfDay(day.zone).toInstant().toEpochMilli(),
            nutrients = listOf(NutrientDetail("Calories", 0.25, "kcal")),
        )))
        val dates = mock<LocalDateSource>()
        val logger = mock<MealLogger>()
        val targets = mock<NutritionTargetRepository>()
        val goals = MutableStateFlow(listOf(NutritionTarget("Calories", 0.0)))
        whenever(dates.current).thenReturn(MutableStateFlow(day))
        whenever(logger.getMealsForDate(any(), any())).thenReturn(meals)
        whenever(targets.getAllTargets()).thenReturn(goals)
        val store = ViewModelStore()
        val model = NutritionDashboardViewModel(logger, targets, dates)
        store.put("dashboard", model)
        try {
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(NutritionSummary(0, 0, hasPositiveIntake = true), model.summary.value.copy(nutrients = emptyList()))
            assertEquals(100, model.summary.value.percentOfTarget)

            meals.value = emptyList()
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(NutritionSummary(0, 0), model.summary.value.copy(nutrients = emptyList()))
            assertEquals(0, model.summary.value.percentOfTarget)

            meals.value = listOf(LoggedMeal(
                id = 1, foodName = "Fractional calories", imageFileName = null,
                timestamp = day.date.atStartOfDay(day.zone).toInstant().toEpochMilli(),
                nutrients = listOf(NutrientDetail("Calories", 0.25, "kcal")),
            ))
            goals.value = listOf(NutritionTarget("Calories", 0.25))
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(NutritionSummary(0, 0, hasPositiveIntake = true, isZeroGoal = false), model.summary.value.copy(nutrients = emptyList()))
            assertEquals(0, model.summary.value.percentOfTarget)
        } finally {
            store.clear()
        }
    }
}
