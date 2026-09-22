package com.example.petu.feature.finance.domain.ai

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.petu.feature.finance.data.model.RawMessageStatus
import com.example.petu.feature.finance.domain.repository.FinanceRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException

@HiltWorker
class FinanceAiEnrichmentWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val repository: FinanceRepository,
    private val enricher: FinanceAiEnricher,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val rawMessageId = inputData.getLong(KEY_RAW_MESSAGE_ID, 0L)
        if (rawMessageId <= 0L) return Result.failure()

        return try {
            enricher.enrich(rawMessageId)
            Result.success()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            if (runAttemptCount < MAX_RETRIES) {
                Result.retry()
            } else {
                val record = repository.getRawMessageById(rawMessageId)
                repository.updateRawMessageResult(
                    rawMessageId,
                    RawMessageStatus.AI_FAILED,
                    record?.resultingTxnId,
                )
                Result.failure()
            }
        }
    }

    companion object {
        const val KEY_RAW_MESSAGE_ID = "raw_message_id"
        private const val MAX_RETRIES = 2
    }
}
