package com.example.petu.feature.finance.domain.async

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.petu.feature.finance.domain.repository.FinanceRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FinanceLocalAiScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val repository: FinanceRepository,
) {
    fun newJobId(): String = UUID.randomUUID().toString()

    fun enqueue(txnId: Long, jobId: String) {
        val request = OneTimeWorkRequestBuilder<FinanceLocalAiWorker>()
            .setInputData(
                Data.Builder()
                    .putLong(KEY_TXN_ID, txnId)
                    .putString(KEY_JOB_ID, jobId)
                    .build(),
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            uniqueName(txnId, jobId),
            ExistingWorkPolicy.KEEP,
            request,
        )
    }

    suspend fun resumeRestoredPending() {
        repository.getPendingAiTxnsSnapshot()
            .filter { it.aiAnalysisStatus in setOf(STATUS_PENDING, STATUS_RUNNING, STATUS_FAILED) }
            .forEach { txn ->
                val jobId = txn.aiJobId ?: newJobId().also { fresh ->
                    repository.upsertTxn(txn.copy(aiJobId = fresh, aiAnalysisStatus = STATUS_PENDING))
                }
                enqueue(txn.id, jobId)
            }
    }

    companion object {
        const val KEY_TXN_ID = "txn_id"
        const val KEY_JOB_ID = "job_id"
        const val STATUS_PENDING = "PENDING"
        const val STATUS_RUNNING = "RUNNING"
        const val STATUS_FAILED = "FAILED"
        const val CHANNEL_ID = "finance.local_ai"
        const val CHANNEL_NAME = "Transaction analysis"
        fun uniqueName(txnId: Long, jobId: String) = "finance.local-ai.$txnId.$jobId"
    }
}
