package com.mrperfectlyfine.petu.feature.nutrition.domain.repository

import com.mrperfectlyfine.petu.feature.nutrition.data.model.NutritionTarget
import kotlinx.coroutines.flow.Flow

interface NutritionTargetRepository {
    fun getAllTargets(): Flow<List<NutritionTarget>>
    suspend fun saveTargets(targets: List<NutritionTarget>)
    suspend fun replaceAll(targets: List<NutritionTarget>) // Add this line
}