package com.example.petu.feature.nutrition.domain.ai.background

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.petu.core.ai.provider.ProviderId
import com.example.petu.core.ai.provider.local.ModelManager
import com.example.petu.core.ai.task.LlmService
import com.example.petu.feature.nutrition.domain.ai.NutritionTasks
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NutritionTextAnalysisScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val store: PendingMealAnalysisStore,
    private val llmService: LlmService,
    private val modelManager: ModelManager,
) {
    /**
     * Returns a durable job only when this exact task currently resolves to a ready
     * local model. Online models keep the existing interactive result flow.
     */
    suspend fun enqueueIfLocal(description: String, timestamp: Long): PendingMealAnalysis? {
        val model = llmService.resolveModel(NutritionTasks.analyzeText)
        if (model.provider != ProviderId.LOCAL || !modelManager.isDownloaded(model.id)) return null
        val job = store.enqueue(description, timestamp, model.id)
        enqueue(job.id, replace = false)
        return job
    }

    suspend fun retry(jobId: String) {
        store.markPending(jobId)
        enqueue(jobId, replace = true)
    }

    suspend fun resumePending() {
        store.snapshot()
            .filter { it.state != PendingMealAnalysisState.FAILED }
            .forEach { job ->
                if (job.state == PendingMealAnalysisState.PROCESSING) store.markPending(job.id)
                enqueue(job.id, replace = false)
            }
    }

    private fun enqueue(jobId: String, replace: Boolean) {
        val request = OneTimeWorkRequestBuilder<NutritionTextAnalysisWorker>()
            .setInputData(workDataOf(NutritionTextAnalysisWorker.KEY_JOB_ID to jobId))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            uniqueWorkName(jobId),
            if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
            request,
        )
    }

    companion object {
        fun uniqueWorkName(jobId: String): String = "nutrition.ai-analysis.$jobId"
    }
}
