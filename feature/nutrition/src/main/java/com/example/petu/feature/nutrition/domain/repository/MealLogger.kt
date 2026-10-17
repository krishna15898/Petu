package com.example.petu.feature.nutrition.domain.repository

import com.example.petu.feature.nutrition.data.model.LoggedMeal
import com.example.petu.feature.nutrition.data.model.SavedMeal
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.ZoneId

interface MealLogger {
    suspend fun logMeal(meal: LoggedMeal): Long
    suspend fun updateMeal(meal: LoggedMeal)
    suspend fun replaceMealPhoto(mealId: Long, expectedName: String, newName: String): Boolean
    fun getAllMeals(): Flow<List<LoggedMeal>>
    suspend fun getMealById(mealId: Long): LoggedMeal?
    suspend fun getPendingAnalysisMealsSnapshot(): List<LoggedMeal>
    fun getMealsForDate(date: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Flow<List<LoggedMeal>>
    suspend fun replaceAll(meals: List<LoggedMeal>)
    suspend fun insertAll(meals: List<LoggedMeal>)
    suspend fun deleteMealById(mealId: Long)
    suspend fun clearDeletedFitbitLog(mealId: Long, logId: Long)
    suspend fun attachFitbitLogOrQueueCleanup(mealId: Long, logId: Long)

    suspend fun insertSavedMeal(savedMeal: SavedMeal)
    fun getAllSavedMeals(): Flow<List<SavedMeal>>
    suspend fun getSavedMealById(id: Int): SavedMeal?
    suspend fun deleteSavedMeal(savedMeal: SavedMeal)
    suspend fun replaceAllSavedMeals(savedMeals: List<SavedMeal>)
}
