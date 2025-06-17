package com.example.nutritrack.domain.repository

import com.example.nutritrack.data.local.model.NutritionTarget
import kotlinx.coroutines.flow.Flow

interface NutritionTargetRepository {
    fun getAllTargets(): Flow<List<NutritionTarget>>
    suspend fun saveTargets(targets: List<NutritionTarget>)
}