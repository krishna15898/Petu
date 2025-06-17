package com.example.nutritrack.data.repository_impl

import com.example.nutritrack.data.local.db.NutritionTargetDao
import com.example.nutritrack.data.local.model.NutritionTarget
import com.example.nutritrack.domain.repository.NutritionTargetRepository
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
}