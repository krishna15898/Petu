package com.example.petu.domain.repository

import com.example.petu.data.local.model.NutritionTarget
import kotlinx.coroutines.flow.Flow

interface NutritionTargetRepository {
    fun getAllTargets(): Flow<List<NutritionTarget>>
    suspend fun saveTargets(targets: List<NutritionTarget>)
}