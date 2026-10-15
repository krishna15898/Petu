package com.example.petu.feature.nutrition.domain.async

import android.content.Context
import androidx.work.*
import com.example.petu.core.common.IoDispatcher
import com.example.petu.core.common.PetuDiagnostics
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collect
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NutritionTargetScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val jobs: NutritionTargetJobs,
    private val gate: com.example.petu.core.backup.BackupStateGate,
    @IoDispatcher dispatcher: CoroutineDispatcher,
) {
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private var recovery: Job? = null
    suspend fun enqueue(jobId: String) {
        val generation = gate.captureCommandGeneration()
        try {
        WorkManager.getInstance(context).enqueueUniqueWork("nutrition.targets.$jobId", ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<NutritionTargetWorker>().setInputData(workDataOf(KEY_JOB_ID to jobId)).build()).await()
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (error: Exception) {
            jobs.fail(jobId, "Couldn’t start background target calculation. Retry when ready.", generation)
            throw error
        }
    }
    suspend fun resumeRestoredPending() {
        jobs.snapshot()?.takeIf { it.status in NutritionTargetJobs.ACTIVE }?.let { enqueue(it.jobId) }
    }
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
