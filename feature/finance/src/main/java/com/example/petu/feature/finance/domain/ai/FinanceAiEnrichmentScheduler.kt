package com.example.petu.feature.finance.domain.ai

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.petu.feature.finance.data.model.RawMessageStatus
import com.example.petu.feature.finance.domain.repository.FinanceRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

interface FinanceAiEnrichmentScheduler {
    fun enqueue(rawMessageId: Long, replace: Boolean = false)
    suspend fun reschedulePending()
}

@Singleton
class WorkManagerFinanceAiEnrichmentScheduler @Inject constructor(
    @param:ApplicationContext context: Context,
    private val repository: FinanceRepository,
) : FinanceAiEnrichmentScheduler {
    private val workManager = WorkManager.getInstance(context)

    override fun enqueue(rawMessageId: Long, replace: Boolean) {
        val request = OneTimeWorkRequestBuilder<FinanceAiEnrichmentWorker>()
            .setInputData(workDataOf(FinanceAiEnrichmentWorker.KEY_RAW_MESSAGE_ID to rawMessageId))
            .build()
        workManager.enqueueUniqueWork(
            workName(rawMessageId),
            if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
            request,
        )
    }

    override suspend fun reschedulePending() {
        repository.getAllRawMessagesSnapshot()
            .asSequence()
            .filter { it.status == RawMessageStatus.AI_PENDING && it.resultingTxnId != null }
            .forEach { enqueue(it.id) }
    }

    private fun workName(rawMessageId: Long): String = "finance.local-ai.$rawMessageId"
}
