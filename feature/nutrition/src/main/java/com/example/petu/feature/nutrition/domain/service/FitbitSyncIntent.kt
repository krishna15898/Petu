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
