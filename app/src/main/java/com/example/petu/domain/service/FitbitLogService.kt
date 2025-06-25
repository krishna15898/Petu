package com.example.petu.domain.service

import com.example.petu.data.local.model.LoggedMeal
import com.example.petu.domain.repository.FitbitAuthRepository
import com.example.petu.domain.repository.MealLogger
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FitbitLogService @Inject constructor(
    private val fitbitAuthRepository: FitbitAuthRepository,
    private val mealLogger: MealLogger // Inject MealLogger to update entries
) {
    suspend fun logMealToFitbitIfConnected(meal: LoggedMeal) {
        if (fitbitAuthRepository.getAccessToken().isNullOrBlank()) return

        val result = fitbitAuthRepository.logFood(meal)

        // If we successfully log to Fitbit and get a logId...
        if (result.isSuccess) {
            val fitbitLogId = result.getOrNull()
            if (fitbitLogId != null) {
                // ...update the meal in our local database with the new ID.
                val updatedMeal = meal.copy(fitbitLogId = fitbitLogId)
                mealLogger.logMeal(updatedMeal)
            }
        }
    }

    suspend fun deleteLogFromFitbitIfConnected(meal: LoggedMeal) {
        val token = fitbitAuthRepository.getAccessToken()
        val logId = meal.fitbitLogId

        // Only proceed if we are connected and this meal has a Fitbit log ID
        if (token.isNullOrBlank() || logId == null) {
            return
        }

        fitbitAuthRepository.deleteFoodLog(logId)
    }
}
