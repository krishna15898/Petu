package com.example.petu.feature.finance.domain.ai

import android.content.Context
import android.content.pm.ServiceInfo
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.example.petu.core.ai.provider.LlmPart
import com.example.petu.core.ai.task.LlmService
import com.example.petu.core.common.AppResult
import com.example.petu.core.common.toUserMessage
import com.example.petu.feature.finance.data.model.Category
import com.example.petu.feature.finance.data.model.CategoryRule
import com.example.petu.feature.finance.data.model.CategorySource
import com.example.petu.feature.finance.data.model.TxnAiStatus
import com.example.petu.feature.finance.domain.repository.FinanceRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException

@HiltWorker
class FinanceAiEnrichmentWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val repository: FinanceRepository,
    private val llmService: LlmService,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val txnId = inputData.getLong(KEY_TXN_ID, -1L)
        if (txnId <= 0L) return Result.failure()

        val queued = repository.getTxnById(txnId) ?: return Result.success()
        if (queued.aiStatus != TxnAiStatus.PENDING) return Result.success()

        val message = queued.sourceMessageBody?.trim().orEmpty()
        val modelId = queued.aiModelId?.trim().orEmpty()
        if (message.isBlank() || modelId.isBlank()) {
            return fail(txnId, "This transaction no longer has enough information for local analysis.")
        }

        FinanceAiNotifications.ensureChannel(applicationContext)
        setForeground(
            ForegroundInfo(
                FinanceAiNotifications.foregroundNotificationId(txnId),
                FinanceAiNotifications.foreground(applicationContext),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            ),
        )

        val userText =
            "Regex title hint: \"${queued.merchant}\"\n" +
                "Current category fallback: ${queued.category.name}\n" +
                "Original transaction message: \"$message\""

        return try {
            when (
                val result = llmService.executeWithModel(
                    task = FinanceTasks.enrichTransaction,
                    modelId = modelId,
                    system = FinancePrompts.enrichTransactionSystem(),
                    parts = listOf(LlmPart.Text(userText)),
                )
            ) {
                is AppResult.Success -> applyResult(txnId, modelId, result.value)
                is AppResult.Failure -> fail(txnId, result.error.toUserMessage())
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            fail(txnId, error.message ?: "Local transaction analysis failed.")
        }
    }

    private suspend fun applyResult(
        txnId: Long,
        modelId: String,
        result: EnrichTransactionResponse,
    ): Result {
        // Re-read after the slow generation. An explicit user edit changes aiStatus
        // away from PENDING, so background work never overwrites the user's decision.
        val current = repository.getTxnById(txnId) ?: return Result.success()
        if (current.aiStatus != TxnAiStatus.PENDING || current.aiModelId != modelId) {
            return Result.success()
        }

        val aiCategory = Category.entries.firstOrNull {
            it.name == result.category.trim().uppercase()
        }
        val mayReplaceCategory =
            current.category == Category.OTHER &&
                current.categorySource != CategorySource.USER &&
                aiCategory != null

        val cleanTitle = result.title.trim().take(MAX_TITLE_CHARS)
        val updated = current.copy(
            merchant = cleanTitle.ifBlank { current.merchant },
            category = if (mayReplaceCategory) checkNotNull(aiCategory) else current.category,
            categorySource = if (mayReplaceCategory) CategorySource.LLM else current.categorySource,
            aiStatus = TxnAiStatus.COMPLETE,
            aiModelId = null,
            aiError = null,
        )
        repository.upsertTxn(updated)

        if (
            mayReplaceCategory &&
            updated.merchantNormalized.isNotBlank() &&
            aiCategory != null
        ) {
            // Cache only the regex-normalized merchant identity. The AI display title
            // is message-specific and must not fragment category learning.
            repository.upsertCategoryRule(
                CategoryRule(
                    merchantNormalized = updated.merchantNormalized,
                    category = aiCategory,
                    source = CategorySource.LLM,
                ),
            )
        }

        FinanceAiNotifications.showCompleted(applicationContext, txnId)
        return Result.success()
    }

    private suspend fun fail(txnId: Long, message: String): Result {
        val current = repository.getTxnById(txnId) ?: return Result.success()
        if (current.aiStatus != TxnAiStatus.PENDING) return Result.success()
        repository.upsertTxn(
            current.copy(
                aiStatus = TxnAiStatus.FAILED,
                aiError = message.take(MAX_ERROR_CHARS),
            ),
        )
        FinanceAiNotifications.showFailed(applicationContext, txnId)
        return Result.success()
    }

    companion object {
        const val KEY_TXN_ID = "txn_id"
        private const val MAX_TITLE_CHARS = 120
        private const val MAX_ERROR_CHARS = 240
    }
}
