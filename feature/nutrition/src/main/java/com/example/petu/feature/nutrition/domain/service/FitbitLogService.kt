package com.example.petu.feature.nutrition.domain.service

import com.example.petu.core.integrations.fitbit.FitbitAuthRepository
import com.example.petu.core.integrations.fitbit.FitbitFoodLogEntry
import com.example.petu.feature.nutrition.data.model.LoggedMeal
import com.example.petu.feature.nutrition.domain.repository.MealLogger
import javax.inject.Inject
import javax.inject.Singleton
import com.example.petu.core.ui.feedback.ActionFeedback

@Singleton
class FitbitLogService @Inject constructor(
    private val fitbitAuthRepository: FitbitAuthRepository,
    private val mealLogger: MealLogger,
    private val feedback: ActionFeedback,
) {
    suspend fun logMealToFitbitIfConnected(meal: LoggedMeal) {
        if (fitbitAuthRepository.getAccessToken().isNullOrBlank()) {
            return
        }

        // If the meal already has a Fitbit ID, it means we should update it.
        if (meal.fitbitLogId != null) {
            updateMealOnFitbitIfConnected(meal)
        } else {
            // Otherwise, log it as a new meal.
            val result = fitbitAuthRepository.logFood(meal.toFitbitFoodLogEntry())
            reportFailure(result)
            if (result.isSuccess) {
                val fitbitLogId = result.getOrNull()
                if (fitbitLogId != null) {
                    val updatedMeal = meal.copy(fitbitLogId = fitbitLogId)
                    // We need to update the existing meal record with the new Fitbit ID.
                    mealLogger.updateMeal(updatedMeal)
                }
            }
        }
    }

    suspend fun updateMealOnFitbitIfConnected(meal: LoggedMeal) {
        val token = fitbitAuthRepository.getAccessToken()
        val logId = meal.fitbitLogId

        if (token.isNullOrBlank() || logId == null) {
            return
        }

        reportFailure(fitbitAuthRepository.updateFoodLog(logId, meal.toFitbitFoodLogEntry()))
    }

    suspend fun deleteLogFromFitbitIfConnected(meal: LoggedMeal): Result<Unit> {
        val logId = meal.fitbitLogId ?: return Result.success(Unit)
        if (fitbitAuthRepository.getAccessToken().isNullOrBlank()) {
            return Result.failure(IllegalStateException("Reconnect Fitbit before deleting this synced meal."))
        }
        return fitbitAuthRepository.deleteFoodLog(logId)
    }

    private fun reportFailure(result: Result<*>) {
        if (result.isFailure) feedback.show("Couldn't sync this meal with Fitbit. Your change is saved on this device. Try again or reconnect Fitbit in Settings.")
    }

    private fun LoggedMeal.toFitbitFoodLogEntry() = FitbitFoodLogEntry(
        foodName = foodName,
        timestampMillis = timestamp,
        nutrients = nutrients.associate { it.name to it.amount },
    )
}
