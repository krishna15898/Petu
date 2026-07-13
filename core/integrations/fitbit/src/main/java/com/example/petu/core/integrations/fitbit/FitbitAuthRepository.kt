package com.example.petu.core.integrations.fitbit

interface FitbitAuthRepository {
    suspend fun exchangeCodeForToken(authCode: String, codeVerifier: String): Result<Unit>
    suspend fun getAccessToken(): String?
    suspend fun logFood(entry: FitbitFoodLogEntry): Result<Long>
    suspend fun deleteFoodLog(foodLogId: Long): Result<Unit>
    suspend fun updateFoodLog(foodLogId: Long, entry: FitbitFoodLogEntry): Result<Unit>
    suspend fun refreshTokenOnAppStart()
}
