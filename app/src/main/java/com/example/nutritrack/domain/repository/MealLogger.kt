package com.example.nutritrack.domain.repository

import com.example.nutritrack.data.local.model.LoggedMeal
import kotlinx.coroutines.flow.Flow

interface MealLogger {
    suspend fun logMeal(meal: LoggedMeal)
    fun getAllMeals(): Flow<List<LoggedMeal>>
}