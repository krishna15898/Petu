package com.example.petu.feature.finance.domain.ai

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.petu.core.ai.provider.ProviderId
import com.example.petu.core.ai.provider.local.ModelManager
import com.example.petu.core.ai.task.LlmService
import com.example.petu.feature.finance.data.model.TxnAiStatus
import com.example.petu.feature.finance.domain.repository.FinanceRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

interface FinanceAiEnrichmentQueue {
    /**
     * Marks a captured transaction pending and schedules background enrichment only
     * when a downloaded local model is actually available. Returns true when queued.
     */
    suspend fun enqueueNew(txnId: Long): Boolean
    fun resume(txnId: Long)
    suspend fun retry(txnId: Long): Boolean
}

@Singleton
class FinanceAiEnrichmentScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val repository: FinanceRepository,
    private val llmService: LlmService,
    private val modelManager: ModelManager,
) : FinanceAiEnrichmentQueue {

    override suspend fun enqueueNew(txnId: Long): Boolean {
        val txn = repository.getTxnById(txnId) ?: return false
        val model = runCatching { llmService.resolveModel(FinanceTasks.enrichTransaction) }.getOrNull()
            ?: return false
        if (model.provider != ProviderId.LOCAL || !modelManager.isDownloaded(model.id)) return false

        repository.upsertTxn(
            txn.copy(
                aiStatus = TxnAiStatus.PENDING,
                aiModelId = model.id,
                aiError = null,
            ),
        )
        enqueueWork(txnId, replace = false)
        return true
    }

    override fun resume(txnId: Long) {
        enqueueWork(txnId, replace = false)
    }

    override suspend fun retry(txnId: Long): Boolean {
        val txn = repository.getTxnById(txnId) ?: return false
        val modelId = txn.aiModelId ?: run {
            val model = runCatching { llmService.resolveModel(FinanceTasks.enrichTransaction) }.getOrNull()
                ?: return false
            if (model.provider != ProviderId.LOCAL || !modelManager.isDownloaded(model.id)) return false
            model.id
        }
        if (!modelManager.isDownloaded(modelId)) return false
        repository.upsertTxn(txn.copy(aiStatus = TxnAiStatus.PENDING, aiModelId = modelId, aiError = null))
        enqueueWork(txnId, replace = true)
        return true
    }

    private fun enqueueWork(txnId: Long, replace: Boolean) {
        if (txnId <= 0L) return
        val request = OneTimeWorkRequestBuilder<FinanceAiEnrichmentWorker>()
            .setInputData(workDataOf(FinanceAiEnrichmentWorker.KEY_TXN_ID to txnId))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            uniqueName(txnId),
            if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
            request,
        )
    }

    private fun uniqueName(txnId: Long): String = "finance.ai-enrichment.$txnId"
}
