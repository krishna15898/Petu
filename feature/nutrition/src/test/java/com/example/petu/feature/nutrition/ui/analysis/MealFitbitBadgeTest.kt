package com.example.petu.feature.nutrition.ui.analysis

import com.example.petu.feature.nutrition.data.model.LoggedMeal
import org.junit.Assert.*
import org.junit.Test

class MealFitbitBadgeTest {
    private val meal = LoggedMeal(7, "One egg", null, 1234, emptyList())
    @Test fun unlinkedHidesEvenAnOldFailedOrSuccessfulRemoteLog() {
        assertNull(mealFitbitBadge(false, meal.copy(fitbitLogId = 88), false))
        assertNull(mealFitbitBadge(false, meal.copy(fitbitLogId = 88, fitbitSyncError = "old failure"), false))
    }
    @Test fun linkedWithoutRemoteLogIsNotSynced() {
        assertEquals(FitbitMealBadge.NotSynced, mealFitbitBadge(true, meal, false))
    }
    @Test fun remoteIdAloneIsSuccessfulOnlyWithoutAFailedOrPendingEdit() {
        val synced = meal.copy(fitbitLogId = 88)
        assertEquals(FitbitMealBadge.Synced, mealFitbitBadge(true, synced, false))
        assertEquals(FitbitMealBadge.NotSynced, mealFitbitBadge(true, synced.copy(fitbitSyncError = "rejected"), false))
        assertEquals(FitbitMealBadge.NotSynced, mealFitbitBadge(true, synced.copy(analysisStatus = "PENDING"), false))
    }
    @Test fun activeSyncDoesNotShowPrematureSuccess() {
        assertEquals(FitbitMealBadge.NotSynced, mealFitbitBadge(true, meal.copy(fitbitLogId = 88), true))
    }
}
