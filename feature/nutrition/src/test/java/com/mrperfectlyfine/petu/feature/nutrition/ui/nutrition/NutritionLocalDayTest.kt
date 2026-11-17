package com.mrperfectlyfine.petu.feature.nutrition.ui.nutrition

import android.os.Looper
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.SavedStateHandle
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.common.LocalDateSource
import com.mrperfectlyfine.petu.core.common.LocalDay
import com.mrperfectlyfine.petu.feature.nutrition.data.model.LoggedMeal
import com.mrperfectlyfine.petu.feature.nutrition.data.model.NutritionTarget
import com.mrperfectlyfine.petu.feature.nutrition.domain.model.NutrientDetail
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.MealLogger
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.NutritionTargetRepository
import com.mrperfectlyfine.petu.feature.nutrition.ui.analysis.DailyAnalysisViewModel
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class NutritionLocalDayTest {
    private val store = ViewModelStore()
    private val utc = ZoneId.of("UTC")
    private val losAngeles = ZoneId.of("America/Los_Angeles")
    private val day1 = LocalDate.of(2026, 10, 9)
    private val day2 = day1.plusDays(1)
    private val past = day1.minusDays(1)
    private val days = MutableStateFlow(LocalDay(day1, utc))
    private val dates = mock<LocalDateSource>()
    private val logger = mock<MealLogger>()
    private val targets = mock<NutritionTargetRepository>()
    // The backing rows never emit or change during these date/zone transitions.
    private val rows = listOf(
        meal(1, "2026-10-09T12:00:00Z", 420.5),
        meal(2, "2026-10-10T00:30:00Z", 140.0),
        meal(3, "2026-10-08T00:30:00Z", 300.0),
        meal(4, "2026-10-08T18:30:00Z", 1000.0),
    )

    @Before fun prepare() {
        whenever(dates.current).thenReturn(days)
        whenever(logger.getMealsForDate(any(), any())).thenAnswer { call ->
            val date = call.getArgument<LocalDate>(0)
            val zone = call.getArgument<ZoneId>(1)
            flowOf(rows.filter { Instant.ofEpochMilli(it.timestamp).atZone(zone).toLocalDate() == date })
        }
        whenever(logger.getAllMeals()).thenReturn(flowOf(rows))
        whenever(targets.getAllTargets()).thenReturn(flowOf(listOf(NutritionTarget("Calories", 2300.0))))
    }

    @After fun close() = store.clear()

    private fun meal(id: Long, instant: String, calories: Double) = LoggedMeal(
        id = id, foodName = "Meal $id", imageFileName = null,
        timestamp = Instant.parse(instant).toEpochMilli(),
        nutrients = listOf(NutrientDetail("Calories", calories, "kcal"), NutrientDetail("Protein", id * 10.0, "g")),
    )

    @Test fun retainedDashboardRebindsForNewDayAndSameDateZoneWithoutRowOrTargetChanges() = runBlocking {
        val model = NutritionDashboardViewModel(logger, targets, dates)
        store.put("dashboard", model)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(NutritionSummary(421, 2300), model.summary.value.copy(nutrients = emptyList()))
        assertEquals(DailyNutrient("Protein", 10, 50), model.summary.value.nutrients.first())

        days.value = LocalDay(day2, utc)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(NutritionSummary(140, 2300), model.summary.value.copy(nutrients = emptyList()))
        assertEquals(DailyNutrient("Protein", 20, 50), model.summary.value.nutrients.first())

        days.value = LocalDay(day2, losAngeles)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(NutritionSummary(0, 2300), model.summary.value.copy(nutrients = emptyList()))
        assertEquals(DailyNutrient("Protein", 0, 50), model.summary.value.nutrients.first())
        verify(logger).getMealsForDate(day1, utc)
        verify(logger).getMealsForDate(day2, utc)
        verify(logger).getMealsForDate(day2, losAngeles)
        verify(logger, never()).updateMeal(any())
        verify(logger, never()).logMeal(any())
        verify(targets, never()).saveTargets(any())
        verify(targets, never()).replaceAll(any())
        Unit
    }

    @Test fun explicitPastSelectionStaysAbsoluteWhileTodayAndCapturedZoneRefresh() = runBlocking {
        val model = DailyAnalysisViewModel(logger, targets, mock(), mock(),
            BackupStateGate(RuntimeEnvironment.getApplication()), dates, SavedStateHandle(), mock())
        store.put("daily", model)
        assertEquals(day1, model.uiState.value.selectedDate)
        assertEquals(day1, model.uiState.value.today)
        val collection = launch(Dispatchers.Main.immediate) { model.uiState.collect { } }
        try {
            shadowOf(Looper.getMainLooper()).idle()
            model.selectDate(past)
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(past, model.uiState.value.selectedDate)
            assertEquals(setOf(3L, 4L), model.uiState.value.mealsForDate.map { it.id }.toSet())

            days.value = LocalDay(day2, utc)
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(day2, model.uiState.value.today)
            assertEquals(past, model.uiState.value.selectedDate)
            assertEquals(setOf(3L, 4L), model.uiState.value.mealsForDate.map { it.id }.toSet())
            assertEquals(1300f, model.uiState.value.dailyTotals.calories.first, 0f)

            days.value = LocalDay(day2, losAngeles)
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(day2, model.uiState.value.today)
            assertEquals(past, model.uiState.value.selectedDate)
            assertEquals(listOf(4L), model.uiState.value.mealsForDate.map { it.id })
            assertEquals(1000f, model.uiState.value.dailyTotals.calories.first, 0f)
            assertEquals(setOf(past.minusDays(1), past, day1), model.uiState.value.loggedDates)
            verify(logger).getMealsForDate(past, losAngeles)
            verify(logger, never()).updateMeal(any())
            verify(logger, never()).logMeal(any())
            Unit
        } finally {
            collection.cancel()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @Test fun recreatedDailyRetainsPastSelectionWhileNewEntryStartsOnCurrentDay() = runBlocking {
        val saved = SavedStateHandle()
        val model = DailyAnalysisViewModel(logger, targets, mock(), mock(),
            BackupStateGate(RuntimeEnvironment.getApplication()), dates, saved, mock())
        store.put("original", model)
        model.selectDate(past)
        shadowOf(Looper.getMainLooper()).idle()

        // A fresh entry ViewModel receives only the serialized handle, with a newer day/zone.
        val restored = SavedStateHandle(saved.keys().associateWith { saved.get<Any?>(it) })
        store.clear()
        days.value = LocalDay(day2, losAngeles)
        val recreated = DailyAnalysisViewModel(logger, targets, mock(), mock(),
            BackupStateGate(RuntimeEnvironment.getApplication()), dates, restored, mock())
        store.put("recreated", recreated)
        assertEquals(past, recreated.uiState.value.selectedDate)
        val collection = launch(Dispatchers.Main.immediate) { recreated.uiState.collect { } }
        try {
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(past, recreated.uiState.value.selectedDate)
            assertEquals(day2, recreated.uiState.value.today)
            assertEquals(listOf(4L), recreated.uiState.value.mealsForDate.map { it.id })
            assertEquals(1000f, recreated.uiState.value.dailyTotals.calories.first, 0f)

            val fresh = DailyAnalysisViewModel(logger, targets, mock(), mock(),
                BackupStateGate(RuntimeEnvironment.getApplication()), dates, SavedStateHandle(), mock())
            store.put("fresh", fresh)
            assertEquals(day2, fresh.uiState.value.selectedDate)
            verify(logger, never()).updateMeal(any())
            verify(logger, never()).logMeal(any())
            verify(logger, never()).deleteMealById(any())
            verify(targets, never()).saveTargets(any())
            verify(targets, never()).replaceAll(any())
            Unit
        } finally {
            collection.cancel()
            shadowOf(Looper.getMainLooper()).idle()
        }
    }
}
