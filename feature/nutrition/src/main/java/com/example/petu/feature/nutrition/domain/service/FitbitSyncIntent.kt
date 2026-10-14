package com.example.petu.feature.nutrition.domain.service

import com.example.petu.feature.nutrition.data.model.LoggedMeal
import com.example.petu.feature.nutrition.domain.repository.MealLogger
import java.util.UUID

/** Persist this returned intent with the meal before calling the external sync. */
internal suspend fun prepareMealForFitbitSync(
    meal: LoggedMeal,
    mealLogger: MealLogger,
    fitbitLogService: FitbitLogService,
): LoggedMeal {
    val latest = if (meal.id > 0) mealLogger.getMealById(meal.id) else null
    val linked = meal.copy(fitbitLogId = latest?.fitbitLogId ?: meal.fitbitLogId)
    return if (linked.fitbitLogId != null || latest?.fitbitSyncError != null || fitbitLogService.isConnected())
        linked.copy(fitbitSyncError = FitbitLogService.PENDING_MESSAGE,
            fitbitSyncAttemptId = UUID.randomUUID().toString())
    else linked
}

/** A successful local save must describe the current remote status explicitly. */
internal suspend fun mealSaveFeedback(
    mealId: Long,
    mealLogger: MealLogger,
    fitbitLogService: FitbitLogService,
    localSuccess: String,
): String {
    val saved = mealLogger.getMealById(mealId) ?: return localSuccess
    val error = saved.fitbitSyncError ?: return localSuccess
    return if (error == FitbitLogService.PENDING_MESSAGE &&
        saved.fitbitSyncAttemptId in fitbitLogService.activeAttempts.value)
        "Meal saved; syncing with Fitbit"
    else FitbitLogService.SYNC_NEEDS_ATTENTION
}
