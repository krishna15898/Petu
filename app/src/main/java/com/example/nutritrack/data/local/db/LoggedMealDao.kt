package com.example.nutritrack.data.local.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.nutritrack.data.local.model.LoggedMeal
import kotlinx.coroutines.flow.Flow

@Dao
interface LoggedMealDao {
    @Query("SELECT * FROM logged_meals ORDER BY timestamp DESC")
    fun getAllLoggedMeals(): Flow<List<LoggedMeal>>

    @Query("SELECT * FROM logged_meals WHERE id = :mealId")
    fun getLoggedMealById(mealId: Long): Flow<LoggedMeal?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLoggedMeal(loggedMeal: LoggedMeal): Long

    @Delete
    suspend fun deleteLoggedMeal(loggedMeal: LoggedMeal)

    @Query("DELETE FROM logged_meals WHERE id = :mealId")
    suspend fun deleteLoggedMealById(mealId: Long)

    @Query("DELETE FROM logged_meals")
    suspend fun deleteAllLoggedMeals()
}
