package com.mrperfectlyfine.petu.feature.nutrition.domain.async

import androidx.room.withTransaction
import com.mrperfectlyfine.petu.core.backup.AutoBackupScheduler
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.feature.nutrition.data.db.AppDatabase
import com.mrperfectlyfine.petu.feature.nutrition.data.model.*
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NutritionTargetJobs @Inject constructor(
    private val db: AppDatabase,
    private val gate: BackupStateGate,
    private val backups: AutoBackupScheduler,
) {
    val state get() = db.nutritionTargetJobDao().observe()
    suspend fun snapshot(): NutritionTargetJob? = gate.withStableState { db.nutritionTargetJobDao().snapshot() }
    private suspend fun baseline() = Json.encodeToString(db.nutritionTargetDao().snapshot().sortedBy { it.name })

    suspend fun queue(profile: TargetCalculationProfile, modelId: String): NutritionTargetJob = gate.withStableState {
        db.withTransaction {
            check(db.nutritionTargetJobDao().snapshot()?.status !in ACTIVE) { "Nutrition targets are already being calculated." }
            NutritionTargetJob(jobId = UUID.randomUUID().toString(), modelId = modelId,
                profileJson = Json.encodeToString(profile), baselineTargetsJson = baseline())
                .also { it.validate(); db.nutritionTargetJobDao().put(it) }
        }.also { backups.requestBackup() }
    }

    suspend fun claim(jobId: String, generation: Long): NutritionTargetJob? = gate.withStableState(generation) {
        db.withTransaction {
            db.nutritionTargetJobDao().snapshot()?.takeIf { it.jobId == jobId && it.status in ACTIVE }
                ?.copy(status = "RUNNING", error = null)?.also { db.nutritionTargetJobDao().put(it) }
        }.also { if (it != null) backups.requestBackup() }
    }

    /** Targets and terminal job state commit together; recovery never repeats a completed AI call. */
    suspend fun complete(jobId: String, targets: List<NutritionTarget>, generation: Long): Boolean = gate.withStableState(generation) {
        db.withTransaction {
            val job = db.nutritionTargetJobDao().snapshot()?.takeIf { it.jobId == jobId && it.status in ACTIVE }
                ?: return@withTransaction false
            if (baseline() != job.baselineTargetsJson) {
                db.nutritionTargetJobDao().put(job.copy(status = "FAILED", error = "Targets changed while AI was calculating. Your current targets were kept. Retry to calculate again."))
            } else {
                db.nutritionTargetDao().saveTargets(targets)
                db.nutritionTargetJobDao().put(job.copy(status = "SUCCEEDED", error = null))
            }
            true
        }.also { if (it) backups.requestBackup() }
    }

    suspend fun fail(jobId: String, message: String, generation: Long) = gate.withStableState(generation) {
        db.withTransaction {
            db.nutritionTargetJobDao().snapshot()?.takeIf { it.jobId == jobId && it.status in ACTIVE }
                ?.let { db.nutritionTargetJobDao().put(it.copy(status = "FAILED", error = message)) }
        }
        backups.requestBackup()
    }

    suspend fun retry(modelId: String): NutritionTargetJob = gate.withStableState {
        require(modelId.isNotBlank())
        db.withTransaction {
            val job = checkNotNull(db.nutritionTargetJobDao().snapshot())
            check(job.status == "FAILED") { "Nutrition targets are already being calculated." }
            job.copy(jobId = UUID.randomUUID().toString(), modelId = modelId, baselineTargetsJson = baseline(), status = "PENDING", error = null)
                .also { db.nutritionTargetJobDao().put(it) }
        }.also { backups.requestBackup() }
    }

    suspend fun restore(job: NutritionTargetJob?) = gate.withStableState {
        job?.validate()
        db.withTransaction {
            db.nutritionTargetJobDao().clear()
            job?.copy(id = 1, jobId = UUID.randomUUID().toString(),
                status = if (job.status in ACTIVE) "PENDING" else job.status)?.let { db.nutritionTargetJobDao().put(it) }
        }
        backups.requestBackup()
    }
    companion object { val ACTIVE = setOf("PENDING", "RUNNING") }
}
