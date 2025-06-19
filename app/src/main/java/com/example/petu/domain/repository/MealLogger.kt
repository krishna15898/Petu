package com.example.petu.domain.repository

import com.example.petu.data.local.model.LoggedMeal
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

interface MealLogger {
    suspend fun logMeal(meal: LoggedMeal): Long
    fun getAllMeals(): Flow<List<LoggedMeal>>
    fun getMealsForDate(date: LocalDate): Flow<List<LoggedMeal>>
    suspend fun replaceAll(meals: List<LoggedMeal>)
    suspend fun insertAll(meals: List<LoggedMeal>)
    suspend fun deleteMealById(mealId: Long) // Add this method
}