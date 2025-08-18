package com.example.petu.domain.repository

import com.example.petu.data.local.model.LoggedMeal

interface FitbitAuthRepository {
    suspend fun exchangeCodeForToken(authCode: String): Result<Unit>
    suspend fun getAccessToken(): String?
    suspend fun logFood(meal: LoggedMeal): Result<Long>
    suspend fun deleteFoodLog(foodLogId: Long): Result<Unit>
    suspend fun updateFoodLog(meal: LoggedMeal): Result<Unit>
    suspend fun refreshTokenOnAppStart()
    suspend fun invalidateAccessTokenForTesting()
}
