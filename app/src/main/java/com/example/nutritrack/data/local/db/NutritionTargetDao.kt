package com.example.nutritrack.data.local.db

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.example.nutritrack.data.local.model.NutritionTarget
import kotlinx.coroutines.flow.Flow

@Dao
interface NutritionTargetDao {

    @Query("SELECT * FROM nutrition_targets")
    fun getAllTargets(): Flow<List<NutritionTarget>>

    @Upsert // This is a convenient annotation that inserts if the entry is new, or updates if it exists.
    suspend fun saveTargets(targets: List<NutritionTarget>)
}