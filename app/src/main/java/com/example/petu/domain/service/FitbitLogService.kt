package com.example.petu.domain.service

import com.example.petu.data.local.model.LoggedMeal
import com.example.petu.domain.repository.FitbitAuthRepository
import com.example.petu.domain.repository.MealLogger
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

        val result = fitbitAuthRepository.logFood(meal)

        if (result.isSuccess) {

            val fitbitLogId = result.getOrNull()

            if (fitbitLogId != null) {
                val updatedMeal = meal.copy(fitbitLogId = fitbitLogId)

                mealLogger.logMeal(updatedMeal)

            }
        }
    }

    suspend fun deleteLogFromFitbitIfConnected(meal: LoggedMeal) {
        val token = fitbitAuthRepository.getAccessToken()
        val logId = meal.fitbitLogId

        if (token.isNullOrBlank() || logId == null) {
            return
        }

        fitbitAuthRepository.deleteFoodLog(logId)
    }
}
