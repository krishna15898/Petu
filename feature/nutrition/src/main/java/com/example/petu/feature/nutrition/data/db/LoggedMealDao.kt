package com.example.petu.feature.nutrition.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.petu.feature.nutrition.data.model.FitbitMealDeletion
import com.example.petu.feature.nutrition.data.model.LoggedMeal
import kotlinx.coroutines.flow.Flow

@Dao
interface LoggedMealDao {

    @Query("SELECT * FROM logged_meals ORDER BY timestamp DESC")
    fun getAllLoggedMeals(): Flow<List<LoggedMeal>>

    @Query("SELECT * FROM logged_meals WHERE id = :mealId")
    fun getLoggedMealById(mealId: Long): Flow<LoggedMeal?>

    @Query("SELECT * FROM logged_meals WHERE id = :mealId LIMIT 1")
    suspend fun getLoggedMealByIdOnce(mealId: Long): LoggedMeal?

    @Query("SELECT * FROM logged_meals WHERE analysisStatus IS NOT NULL")
    suspend fun getPendingAnalysisMealsSnapshot(): List<LoggedMeal>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLoggedMeal(loggedMeal: LoggedMeal): Long

    @Update
    suspend fun updateLoggedMeal(loggedMeal: LoggedMeal)

    @Query("UPDATE logged_meals SET imageFileName = :newName WHERE id = :mealId AND imageFileName = :expectedName")
    suspend fun replaceMealPhoto(mealId: Long, expectedName: String, newName: String): Int

    @Delete
    suspend fun deleteLoggedMeal(loggedMeal: LoggedMeal)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertFitbitDeletion(deletion: FitbitMealDeletion)

    @Query("SELECT logId FROM fitbit_meal_deletions")
    fun pendingFitbitDeletions(): Flow<List<Long>>

    @Query("SELECT attempts FROM fitbit_meal_deletions WHERE logId = :logId")
    suspend fun fitbitDeletionAttempts(logId: Long): Int?

    @Query("UPDATE fitbit_meal_deletions SET attempts = attempts + 1 WHERE logId = :logId AND attempts < 4")
    suspend fun claimFitbitDeletionAttempt(logId: Long): Int

    @Query("DELETE FROM fitbit_meal_deletions WHERE logId = :logId")
    suspend fun retireFitbitDeletion(logId: Long)

    /** Commit the last durable remote ID and local removal together, before scheduling. */
    @Transaction
    suspend fun deleteLoggedMealAndQueueFitbit(mealId: Long) {
        val meal = getLoggedMealByIdOnce(mealId) ?: return
        meal.fitbitLogId?.takeIf { it > 0 }?.let { insertFitbitDeletion(FitbitMealDeletion(it)) }
        deleteLoggedMealById(mealId)
    }

    /** Ordinary edits cannot clear/replace a link attached by a concurrent upload. */
    @Transaction
    suspend fun updateLoggedMealKeepingFitbitId(meal: LoggedMeal) {
        val current = getLoggedMealByIdOnce(meal.id) ?: return
        updateLoggedMeal(meal.copy(fitbitLogId = current.fitbitLogId))
    }

    /** Persist a confirmed remote removal without changing newer edits or another link. */
    @Query("UPDATE logged_meals SET fitbitLogId = NULL WHERE id = :mealId AND fitbitLogId = :logId")
    suspend fun clearDeletedFitbitLog(mealId: Long, logId: Long): Int

    /** Attach only the returned ID, preserving concurrent edits; otherwise retain cleanup. */
    @Transaction
    suspend fun attachFitbitLogOrQueueCleanup(mealId: Long, logId: Long): Boolean {
        require(logId > 0)
        val current = getLoggedMealByIdOnce(mealId)
        if (current?.fitbitLogId == logId) return true
        if (current != null && current.fitbitLogId == null) {
            updateLoggedMeal(current.copy(fitbitLogId = logId))
            return true
        }
        insertFitbitDeletion(FitbitMealDeletion(logId))
        return false
    }

    @Query("DELETE FROM logged_meals WHERE id = :mealId")
    suspend fun deleteLoggedMealById(mealId: Long)

    @Query("DELETE FROM logged_meals")
    suspend fun deleteAllLoggedMeals()

    // --- ADD THE FOLLOWING METHODS ---

    /**
     * Selects all meals where the timestamp is within a given range (e.g., a single day).
     */
    @Query("SELECT * FROM logged_meals WHERE timestamp >= :startOfDay AND timestamp < :endOfDay ORDER BY timestamp DESC")
    fun getMealsForDay(startOfDay: Long, endOfDay: Long): Flow<List<LoggedMeal>>

    /**
     * Inserts a list of meals into the database. If a meal with the same ID already
     * exists, it will be replaced.
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(meals: List<LoggedMeal>)

    /**
     * Deletes all existing meals from the table.
     */
    @Query("DELETE FROM logged_meals")
    suspend fun deleteAll()

    /**
     * A transactional method that first deletes all existing meals and then inserts a
     * new list. This is used for the "Replace All" import functionality.
     */
    @Transaction
    suspend fun replaceAll(meals: List<LoggedMeal>) {
        deleteAll()
        insertAll(meals)
    }
}
