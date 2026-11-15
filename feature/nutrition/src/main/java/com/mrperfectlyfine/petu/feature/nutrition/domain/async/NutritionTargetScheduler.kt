package com.mrperfectlyfine.petu.feature.nutrition.domain.async

import android.content.Context
import androidx.work.*
import com.mrperfectlyfine.petu.core.common.IoDispatcher
import com.mrperfectlyfine.petu.core.common.PetuDiagnostics
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collect
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NutritionTargetScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val jobs: NutritionTargetJobs,
    private val gate: com.mrperfectlyfine.petu.core.backup.BackupStateGate,
    @IoDispatcher dispatcher: CoroutineDispatcher,
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private var recovery: Job? = null
    suspend fun enqueue(jobId: String) = gate.withStableState {
        val current = jobs.snapshot()
        if (current?.jobId != jobId || current.status !in NutritionTargetJobs.ACTIVE) return@withStableState
        val generation = gate.state.value.generation
        try {
            WorkManager.getInstance(context).enqueueUniqueWork("nutrition.targets.$jobId", ExistingWorkPolicy.KEEP,
                OneTimeWorkRequestBuilder<NutritionTargetWorker>().setInputData(workDataOf(KEY_JOB_ID to jobId)).build()).await()
            Unit
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (error: Exception) {
            jobs.fail(jobId, "Couldn’t start background target calculation. Retry when ready.", generation)
            throw error
        }
    }
    /** The recovery scope owns no restore lease; enqueue waits until import/rollback is stable. */
    suspend fun resumeRestoredPending() { resumePending() }
    @Synchronized fun resumePending() {
        if (recovery?.isActive == true) return
        recovery = scope.launch {
            try { jobs.state.collect { job ->
                if (job?.status in NutritionTargetJobs.ACTIVE) try { enqueue(checkNotNull(job).jobId) }
                catch (cancelled: CancellationException) { throw cancelled }
                catch (error: Exception) { PetuDiagnostics.failure("nutrition.targets", "enqueue_failed", error) }
            } } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) { PetuDiagnostics.failure("nutrition.targets", "recovery_failed", error) }
        }
    }
    companion object { const val KEY_JOB_ID = "target_job_id" }
}
