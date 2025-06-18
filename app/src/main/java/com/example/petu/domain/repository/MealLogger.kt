package com.example.petu.domain.repository

import com.example.petu.data.local.model.LoggedMeal
import kotlinx.coroutines.flow.Flow

interface MealLogger {
    suspend fun logMeal(meal: LoggedMeal)
    fun getAllMeals(): Flow<List<LoggedMeal>>
    // Add this new method
    fun getMealsForDate(startTime: Long, endTime: Long): Flow<List<LoggedMeal>>
}