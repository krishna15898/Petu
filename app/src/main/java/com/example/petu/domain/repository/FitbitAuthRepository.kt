package com.example.petu.domain.repository

interface FitbitAuthRepository {
    suspend fun exchangeCodeForToken(authCode: String): Result<Unit>
    suspend fun getAccessToken(): String?
    suspend fun logFood(calories: Int, foodName: String): Result<Unit>
}
