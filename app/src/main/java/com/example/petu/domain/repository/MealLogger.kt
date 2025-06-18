package com.example.petu.domain.repository

import com.example.petu.data.local.model.LoggedMeal
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

interface MealLogger {
    suspend fun logMeal(meal: LoggedMeal)
    fun getAllMeals(): Flow<List<LoggedMeal>>
    // Corrected to use LocalDate for better type safety and clarity
    fun getMealsForDate(date: LocalDate): Flow<List<LoggedMeal>>
    suspend fun replaceAll(meals: List<LoggedMeal>)
}