package com.example.petu.feature.finance.domain.ai.background

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.petu.core.ai.provider.LlmPart
import com.example.petu.core.ai.task.LlmService
import com.example.petu.core.common.AppResult
import com.example.petu.core.common.toUserMessage
import com.example.petu.feature.finance.data.model.Category
import com.example.petu.feature.finance.data.model.CategoryRule
import com.example.petu.feature.finance.data.model.CategorySource
import com.example.petu.feature.finance.domain.ai.FinancePrompts
import com.example.petu.feature.finance.domain.ai.FinanceTasks
import com.example.petu.feature.finance.domain.repository.FinanceRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException

@HiltWorker
class FinanceAiEnrichmentWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val store: FinanceAiJobStore,
    private val llmService: LlmService,
    private val repository: FinanceRepository,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val jobId = inputData.getString(KEY_JOB_ID) ?: return Result.failure()
        val job = store.get(jobId) ?: return Result.success()
        val startingTxn = repository.getTxnById(job.txnId)
            ?: run {
                store.remove(jobId)
                return Result.success()
            }
        val body = startingTxn.sourceMessageBody
            ?: run {
                store.remove(jobId)
                return Result.success()
            }

        setForeground(FinanceAiNotifications.foregroundInfo(applicationContext, job))
        store.markProcessing(jobId)
        return try {
            val errors = mutableListOf<String>()
            var title: String? = null
            var category: Category? = null

            if (job.needsTitle) {
                val modelId = job.titleModelId
                if (modelId == null) {
                    errors += "No local title model"
                } else {
                    val hintLine = startingTxn.merchant.takeIf { it.isNotBlank() }?.let {
                        "\nA regex pass guessed the merchant/counterparty might be: \"$it\" (could be wrong or just an account descriptor)."
                    }.orEmpty()
                    when (
                        val result = llmService.executeWithModelId(
                            task = FinanceTasks.extractTitle,
                            modelId = modelId,
                            system = FinancePrompts.extractTitleSystem(),
                            parts = listOf(LlmPart.Text("Transaction message: \"$body\"$hintLine")),
                        )
                    ) {
                        is AppResult.Success -> title = result.value.title.trim().takeIf { it.isNotBlank() }
                        is AppResult.Failure -> errors += result.error.toUserMessage()
                    }
                }
            }

            if (job.needsCategory) {
                val modelId = job.categoryModelId
                if (modelId == null) {
                    errors += "No local category model"
                } else {
                    when (
                        val result = llmService.executeWithModelId(
                            task = FinanceTasks.categorize,
                            modelId = modelId,
                            system = FinancePrompts.categorizeSystem(),
                            parts = listOf(
                                LlmPart.Text(
                                    "Merchant/transaction description (regex-guessed, may be uninformative): " +
                                        "\"${startingTxn.merchant}\"\nFull original message: \"$body\"",
                                ),
                            ),
                        )
                    ) {
                        is AppResult.Success -> {
                            val normalized = result.value.category.trim().uppercase()
                            category = Category.entries.firstOrNull { it.name == normalized }
                            if (category == null) errors += "Local model returned an unknown category"
                        }
                        is AppResult.Failure -> errors += result.error.toUserMessage()
                    }
                }
            }

            val current = repository.getTxnById(job.txnId)
            if (current == null) {
                store.remove(jobId)
                return Result.success()
            }

            var updated = current
            if (title != null && current.merchant == job.initialMerchant) {
                updated = updated.copy(merchant = title!!)
            }
            if (
                category != null &&
                current.category.name == job.initialCategory &&
                current.categorySource.name == job.initialCategorySource
            ) {
                updated = updated.copy(category = category!!, categorySource = CategorySource.LLM)
                if (current.merchantNormalized.isNotBlank()) {
                    repository.upsertCategoryRule(
                        CategoryRule(current.merchantNormalized, category!!, CategorySource.LLM),
                    )
                }
            }
            if (updated != current) repository.upsertTxn(updated)

            if (errors.isEmpty()) {
                store.remove(jobId)
                FinanceAiNotifications.notifyCompleted(applicationContext, updated, jobId)
            } else {
                store.markFailed(jobId, errors.distinct().joinToString("; "))
                FinanceAiNotifications.cancelProcessing(applicationContext, jobId)
            }
            Result.success()
        } catch (cancelled: CancellationException) {
            store.markPending(jobId)
            throw cancelled
        } catch (error: Exception) {
            store.markFailed(jobId, error.message ?: "Transaction analysis failed")
            FinanceAiNotifications.cancelProcessing(applicationContext, jobId)
            Result.success()
        }
    }

    companion object {
        const val KEY_JOB_ID = "job_id"
    }
}
