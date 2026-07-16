package com.example.petu.feature.nutrition.domain.service

import com.example.petu.core.integrations.fitbit.FitbitAuthRepository
import com.example.petu.core.integrations.fitbit.FitbitFoodLogEntry
import com.example.petu.feature.nutrition.data.model.LoggedMeal
import com.example.petu.feature.nutrition.domain.repository.MealLogger
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FitbitLogService @Inject constructor(
    private val fitbitAuthRepository: FitbitAuthRepository,
    private val mealLogger: MealLogger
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

        fitbitAuthRepository.updateFoodLog(logId, meal.toFitbitFoodLogEntry())
    }

    suspend fun deleteLogFromFitbitIfConnected(meal: LoggedMeal) {
        val token = fitbitAuthRepository.getAccessToken()
        val logId = meal.fitbitLogId

        if (token.isNullOrBlank() || logId == null) {
            return
        }

        fitbitAuthRepository.deleteFoodLog(logId)
    }

    private fun LoggedMeal.toFitbitFoodLogEntry() = FitbitFoodLogEntry(
        foodName = foodName,
        timestampMillis = timestamp,
        nutrients = nutrients.associate { it.name to it.amount },
    )
}