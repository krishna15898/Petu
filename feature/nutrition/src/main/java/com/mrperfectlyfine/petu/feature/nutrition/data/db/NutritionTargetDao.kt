package com.mrperfectlyfine.petu.feature.nutrition.data.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.mrperfectlyfine.petu.feature.nutrition.data.model.NutritionTarget
import kotlinx.coroutines.flow.Flow

@Dao
interface NutritionTargetDao {

    @Query("SELECT * FROM nutrition_targets")
    fun getAllTargets(): Flow<List<NutritionTarget>>

    @Query("SELECT * FROM nutrition_targets")
    suspend fun snapshot(): List<NutritionTarget>

    @Upsert
    suspend fun saveTargets(targets: List<NutritionTarget>)

    // --- ADD THE FOLLOWING METHODS ---

    @Query("DELETE FROM nutrition_targets")
    suspend fun deleteAll()

    /**
     * Deletes all existing targets and inserts a new list within a single database transaction.
     * This ensures the operation is atomic and data remains consistent.
     */
    @Transaction
    suspend fun replaceAll(targets: List<NutritionTarget>) {
        deleteAll()
        saveTargets(targets) // Reuses the existing upsert logic
    }
}