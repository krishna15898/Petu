package com.mrperfectlyfine.petu.feature.nutrition.domain.repository

import com.mrperfectlyfine.petu.feature.nutrition.data.model.LoggedMeal
import com.mrperfectlyfine.petu.feature.nutrition.data.model.SavedMeal
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.ZoneId

interface MealLogger {
    suspend fun logMeal(meal: LoggedMeal): Long
    suspend fun hasLoggedPhoto(filename: String): Boolean
    suspend fun updateMeal(meal: LoggedMeal)
    suspend fun replaceMealPhoto(mealId: Long, expectedName: String, newName: String): Boolean
    fun getAllMeals(): Flow<List<LoggedMeal>>
    suspend fun getMealById(mealId: Long): LoggedMeal?
    suspend fun getPendingAnalysisMealsSnapshot(): List<LoggedMeal>
    fun getMealsForDate(date: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Flow<List<LoggedMeal>>
    suspend fun replaceAll(meals: List<LoggedMeal>)
    suspend fun insertAll(meals: List<LoggedMeal>)
    suspend fun deleteMealById(mealId: Long)
    suspend fun clearDeletedGoogleHealthLog(mealId: Long, logId: String)
    suspend fun attachGoogleHealthLogOrQueueCleanup(mealId: Long, logId: String)

    suspend fun updateGoogleHealthWriteState(mealId: Long, attempt: String, clear: Boolean, operation: String?, accountId: String? = null): Boolean {
        val current = getMealById(mealId) ?: return false
        if (clear) {
            if (current.googleHealthWriteState != attempt) return false
        } else if (current.fitbitSyncAttemptId != attempt ||
            (current.googleHealthWriteState != null && current.googleHealthWriteState != attempt)) return false
        updateMeal(current.copy(googleHealthWriteState = if (clear) null else attempt,
            googleHealthOperationName = if (clear) null else operation))
        return true
    }
    suspend fun completeGoogleHealthUpload(attempt: String) = Unit
    suspend fun applyConfirmedGoogleHealthUpload(mealId: Long, logName: String, attempt: String) {
        attachGoogleHealthLogOrQueueCleanup(mealId, logName)
        completeGoogleHealthUpload(attempt)
    }
    suspend fun clearReviewedGoogleHealthSync(expected: LoggedMeal): Boolean {
        if (getMealById(expected.id) != expected) return false
        updateMeal(expected.copy(fitbitLogId = null, googleHealthWriteState = null, googleHealthOperationName = null))
        return true
    }

    suspend fun insertSavedMeal(savedMeal: SavedMeal)
    fun getAllSavedMeals(): Flow<List<SavedMeal>>
    suspend fun getSavedMealById(id: Int): SavedMeal?
    suspend fun deleteSavedMeal(savedMeal: SavedMeal)
    suspend fun replaceAllSavedMeals(savedMeals: List<SavedMeal>)
}
