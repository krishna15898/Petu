package com.example.petu.feature.finance.domain.async

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.petu.feature.finance.domain.repository.FinanceRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FinanceLocalAiScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val repository: FinanceRepository,
) {
    fun enqueue(txnId: Long) {
        val request = OneTimeWorkRequestBuilder<FinanceLocalAiWorker>()
            .setInputData(Data.Builder().putLong(KEY_TXN_ID, txnId).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            uniqueName(txnId),
            ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    suspend fun resumeRestoredPending() {
        repository.getPendingAiTxnsSnapshot()
            .filter { it.aiAnalysisStatus in setOf(STATUS_PENDING, STATUS_RUNNING, STATUS_FAILED) }
            .forEach { enqueue(it.id) }
    }

    companion object {
        const val KEY_TXN_ID = "txn_id"
        const val STATUS_PENDING = "PENDING"
        const val STATUS_RUNNING = "RUNNING"
        const val STATUS_FAILED = "FAILED"
        const val CHANNEL_ID = "finance.local_ai"
        const val CHANNEL_NAME = "Transaction analysis"
        fun uniqueName(txnId: Long) = "finance.local-ai.$txnId"
    }
}
