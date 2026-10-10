package com.example.petu.feature.nutrition.data.repository

import com.example.petu.core.backup.AutoBackupScheduler
import com.example.petu.core.backup.BackupStateGate
import com.example.petu.feature.nutrition.data.db.NutritionTargetDao
import com.example.petu.feature.nutrition.data.model.NutritionTarget
import com.example.petu.feature.nutrition.domain.repository.NutritionTargetRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class RoomNutritionTargetRepositoryImpl @Inject constructor(
    private val dao: NutritionTargetDao,
    private val autoBackupScheduler: AutoBackupScheduler,
    private val backupStateGate: BackupStateGate,
) : NutritionTargetRepository {

    override fun getAllTargets(): Flow<List<NutritionTarget>> {
        return dao.getAllTargets()
    }

    override suspend fun saveTargets(targets: List<NutritionTarget>) = backupStateGate.withStableState {
        dao.saveTargets(targets)
        autoBackupScheduler.requestBackup()
    }

    // Add the implementation for the new method
    override suspend fun replaceAll(targets: List<NutritionTarget>) = backupStateGate.withStableState {
        dao.replaceAll(targets)
        autoBackupScheduler.requestBackup()
    }
}
