package com.example.petu.data.repository_impl

import com.example.petu.data.local.db.NutritionTargetDao
import com.example.petu.data.local.model.NutritionTarget
import com.example.petu.domain.repository.NutritionTargetRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class RoomNutritionTargetRepositoryImpl @Inject constructor(
    private val dao: NutritionTargetDao
) : NutritionTargetRepository {

    override fun getAllTargets(): Flow<List<NutritionTarget>> {
        return dao.getAllTargets()
    }

    override suspend fun saveTargets(targets: List<NutritionTarget>) {
        dao.saveTargets(targets)
    }

    // Add the implementation for the new method
    override suspend fun replaceAll(targets: List<NutritionTarget>) {
        dao.replaceAll(targets)
    }
}