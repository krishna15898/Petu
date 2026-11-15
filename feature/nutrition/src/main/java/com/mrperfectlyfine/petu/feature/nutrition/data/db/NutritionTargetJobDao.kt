package com.mrperfectlyfine.petu.feature.nutrition.data.db

import androidx.room.*
import com.mrperfectlyfine.petu.feature.nutrition.data.model.NutritionTargetJob
import kotlinx.coroutines.flow.Flow

@Dao
interface NutritionTargetJobDao {
    @Query("SELECT * FROM nutrition_target_jobs WHERE id = 1")
    fun observe(): Flow<NutritionTargetJob?>
    @Query("SELECT * FROM nutrition_target_jobs WHERE id = 1")
    suspend fun snapshot(): NutritionTargetJob?
    @Upsert suspend fun put(job: NutritionTargetJob)
    @Query("DELETE FROM nutrition_target_jobs") suspend fun clear()
}
