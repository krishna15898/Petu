package com.example.petu.feature.finance.domain.ai.background

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.petu.core.ai.provider.ProviderId
import com.example.petu.core.ai.provider.local.ModelManager
import com.example.petu.core.ai.task.LlmService
import com.example.petu.feature.finance.data.model.Txn
import com.example.petu.feature.finance.domain.ai.FinanceTasks
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

data class FinanceAiPlan(
    val needsTitle: Boolean,
    val needsCategory: Boolean,
    val titleModelId: String? = null,
    val categoryModelId: String? = null,
)

interface FinanceAiEnrichmentQueue {
    suspend fun plan(needsTitle: Boolean, needsCategory: Boolean): FinanceAiPlan?
    suspend fun enqueue(txn: Txn, plan: FinanceAiPlan)
}

object NoOpFinanceAiEnrichmentQueue : FinanceAiEnrichmentQueue {
    override suspend fun plan(needsTitle: Boolean, needsCategory: Boolean): FinanceAiPlan? = null
    override suspend fun enqueue(txn: Txn, plan: FinanceAiPlan) = Unit
}

@Singleton
class FinanceAiEnrichmentScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val store: FinanceAiJobStore,
    private val llmService: LlmService,
    private val modelManager: ModelManager,
) : FinanceAiEnrichmentQueue {

    override suspend fun plan(needsTitle: Boolean, needsCategory: Boolean): FinanceAiPlan? {
        if (!needsTitle && !needsCategory) return null

        val titleModel = if (needsTitle) llmService.resolveModel(FinanceTasks.extractTitle) else null
        val categoryModel = if (needsCategory) llmService.resolveModel(FinanceTasks.categorize) else null

        if (titleModel != null &&
            (titleModel.provider != ProviderId.LOCAL || !modelManager.isDownloaded(titleModel.id))
        ) return null
        if (categoryModel != null &&
            (categoryModel.provider != ProviderId.LOCAL || !modelManager.isDownloaded(categoryModel.id))
        ) return null

        return FinanceAiPlan(
            needsTitle = needsTitle,
            needsCategory = needsCategory,
            titleModelId = titleModel?.id,
            categoryModelId = categoryModel?.id,
        )
    }

    override suspend fun enqueue(txn: Txn, plan: FinanceAiPlan) {
        val job = store.enqueue(txn, plan)
        enqueueWork(job.id, replace = false)
    }

    suspend fun retry(jobId: String) {
        store.markPending(jobId)
        enqueueWork(jobId, replace = true)
    }

    suspend fun resumePending() {
        store.snapshot()
            .filter { it.state != FinanceAiJobState.FAILED }
            .forEach { job ->
                if (job.state == FinanceAiJobState.PROCESSING) store.markPending(job.id)
                enqueueWork(job.id, replace = false)
            }
    }

    private fun enqueueWork(jobId: String, replace: Boolean) {
        val request = OneTimeWorkRequestBuilder<FinanceAiEnrichmentWorker>()
            .setInputData(workDataOf(FinanceAiEnrichmentWorker.KEY_JOB_ID to jobId))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            uniqueWorkName(jobId),
            if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
            request,
        )
    }

    companion object {
        fun uniqueWorkName(jobId: String): String = "finance.ai-enrichment.$jobId"
    }
}
