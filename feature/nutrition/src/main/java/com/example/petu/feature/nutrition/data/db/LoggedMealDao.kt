package com.example.petu.feature.nutrition.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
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

    @Query("SELECT * FROM logged_meals WHERE analysisStatus = 'PENDING' ORDER BY timestamp ASC")
    suspend fun getPendingAnalysisMeals(): List<LoggedMeal>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLoggedMeal(loggedMeal: LoggedMeal): Long

    @Update
    suspend fun updateLoggedMeal(loggedMeal: LoggedMeal)

    @Delete
    suspend fun deleteLoggedMeal(loggedMeal: LoggedMeal)

    @Query("DELETE FROM logged_meals WHERE id = :mealId")
    suspend fun deleteLoggedMealById(mealId: Long)

    @Query("DELETE FROM logged_meals")
    suspend fun deleteAllLoggedMeals()

    // --- ADD THE FOLLOWING METHODS ---

    /**
     * Selects all meals where the timestamp is within a given range (e.g., a single day).
     */
    @Query("SELECT * FROM logged_meals WHERE timestamp BETWEEN :startOfDay AND :endOfDay ORDER BY timestamp DESC")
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