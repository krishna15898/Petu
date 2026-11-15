package com.mrperfectlyfine.petu.feature.nutrition.ui.analysis

import com.mrperfectlyfine.petu.feature.nutrition.data.model.LoggedMeal
import org.junit.Assert.*
import org.junit.Test

class MealGoogleHealthBadgeTest {
    private val meal = LoggedMeal(7, "One egg", null, 1234, emptyList())
    @Test fun unlinkedHidesEvenAnOldFailedOrSuccessfulRemoteLog() {
        assertNull(mealGoogleHealthBadge(false, meal.copy(googleHealthLogName = "users/test-user/dataTypes/nutrition-log/dataPoints/88"), false))
        assertNull(mealGoogleHealthBadge(false, meal.copy(googleHealthLogName = "users/test-user/dataTypes/nutrition-log/dataPoints/88", fitbitSyncError = "old failure"), false))
    }
    @Test fun linkedWithoutRemoteLogIsNotSynced() {
        assertEquals(GoogleHealthMealBadge.NotSynced, mealGoogleHealthBadge(true, meal, false, "test-user"))
    }
    @Test fun remoteIdAloneIsSuccessfulOnlyWithoutAFailedOrPendingEdit() {
        val synced = meal.copy(googleHealthLogName = "users/test-user/dataTypes/nutrition-log/dataPoints/88")
        assertEquals(GoogleHealthMealBadge.Synced, mealGoogleHealthBadge(true, synced, false, "test-user"))
        assertEquals(GoogleHealthMealBadge.NotSynced, mealGoogleHealthBadge(true, synced.copy(fitbitSyncError = "rejected"), false, "test-user"))
        assertEquals(GoogleHealthMealBadge.NotSynced, mealGoogleHealthBadge(true, synced.copy(analysisStatus = "PENDING"), false, "test-user"))
    }
    @Test fun activeSyncDoesNotShowPrematureSuccess() {
        assertEquals(GoogleHealthMealBadge.NotSynced, mealGoogleHealthBadge(true, meal.copy(googleHealthLogName = "users/test-user/dataTypes/nutrition-log/dataPoints/88"), true, "test-user"))
    }
}
