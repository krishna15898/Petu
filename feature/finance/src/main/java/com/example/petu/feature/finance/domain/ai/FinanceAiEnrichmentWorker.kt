package com.example.petu.feature.finance.domain.ai

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.petu.feature.finance.data.model.Category
import com.example.petu.feature.finance.data.model.CategoryRule
import com.example.petu.feature.finance.data.model.CategorySource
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
    private val categorizer: FinanceCategorizer,
    private val titleExtractor: FinanceTitleExtractor,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val rawMessageId = inputData.getLong(KEY_RAW_MESSAGE_ID, 0L)
        if (rawMessageId <= 0L) return Result.failure()

        val record = repository.getRawMessageById(rawMessageId) ?: return Result.success()
        if (record.status != RawMessageStatus.AI_PENDING) return Result.success()
        val txnId = record.resultingTxnId ?: return Result.failure()
        val txn = repository.getTxnById(txnId) ?: return Result.success()

        return try {
            val title = titleExtractor.extractTitle(
                messageBody = record.body,
                merchantHint = txn.merchant.takeIf(String::isNotBlank),
            )

            var category = txn.category
            var categorySource = txn.categorySource
            if (
                category == Category.OTHER &&
                categorySource == CategorySource.RULE &&
                txn.merchantNormalized.isNotBlank()
            ) {
                val inferred = categorizer.categorize(
                    merchantRaw = txn.merchant.ifBlank { txn.merchantNormalized },
                    messageBody = record.body,
                )
                if (inferred != null) {
                    category = inferred
                    categorySource = CategorySource.LLM
                    repository.upsertCategoryRule(
                        CategoryRule(txn.merchantNormalized, inferred, CategorySource.LLM),
                    )
                }
            }

            repository.upsertTxn(
                txn.copy(
                    merchant = title?.takeIf(String::isNotBlank) ?: txn.merchant,
                    category = category,
                    categorySource = categorySource,
                ),
            )
            repository.updateRawMessageResult(
                rawMessageId,
                RawMessageStatus.AUTO_MATCHED,
                txnId,
            )
            Result.success()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            if (runAttemptCount < MAX_RETRIES) {
                Result.retry()
            } else {
                repository.updateRawMessageResult(
                    rawMessageId,
                    RawMessageStatus.AI_FAILED,
                    txnId,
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
