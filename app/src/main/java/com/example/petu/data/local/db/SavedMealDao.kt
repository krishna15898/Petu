package com.example.petu.data.local.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.petu.data.local.model.SavedMeal
import kotlinx.coroutines.flow.Flow

@Dao
interface SavedMealDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSavedMeal(savedMeal: SavedMeal)

    @Query("SELECT * FROM saved_meals ORDER BY name ASC")
    fun getAllSavedMeals(): Flow<List<SavedMeal>>

    @Delete
    suspend fun deleteSavedMeal(savedMeal: SavedMeal)
}
