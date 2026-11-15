package com.mrperfectlyfine.petu.feature.nutrition.domain.service

import com.mrperfectlyfine.petu.feature.nutrition.data.model.LoggedMeal
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.MealLogger
import java.util.UUID

/** Persist this returned intent with the meal before calling the external sync. */
internal suspend fun prepareMealForGoogleHealthSync(
    meal: LoggedMeal,
    mealLogger: MealLogger,
    fitbitLogService: GoogleHealthLogService,
): LoggedMeal {
    val latest = if (meal.id > 0) mealLogger.getMealById(meal.id) else null
    val linked = meal.copy(googleHealthLogName = latest?.googleHealthLogName ?: meal.googleHealthLogName,
        fitbitLogId = latest?.fitbitLogId ?: meal.fitbitLogId,
        googleHealthWriteState = latest?.googleHealthWriteState ?: meal.googleHealthWriteState,
        googleHealthOperationName = latest?.googleHealthOperationName ?: meal.googleHealthOperationName)
    if (fitbitLogService.isSyncDisabled) return if (latest == null) linked else linked.copy(
        fitbitSyncError = latest.fitbitSyncError, fitbitSyncAttemptId = latest.fitbitSyncAttemptId,
    )
    return if (linked.googleHealthLogName != null || linked.fitbitLogId != null || linked.googleHealthWriteState != null || latest?.fitbitSyncError != null || fitbitLogService.isConnected())
        linked.copy(fitbitSyncError = GoogleHealthLogService.PENDING_MESSAGE,
            fitbitSyncAttemptId = UUID.randomUUID().toString())
    else linked
}
