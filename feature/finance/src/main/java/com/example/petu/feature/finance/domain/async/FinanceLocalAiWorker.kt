package com.example.petu.feature.finance.domain.async

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.net.Uri
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.example.petu.core.ai.provider.LlmPart
import com.example.petu.core.ai.task.LlmService
import com.example.petu.core.common.AppError
import com.example.petu.core.common.AppResult
import com.example.petu.core.common.toUserMessage
import com.example.petu.core.miniapp.PetuDeepLinks
import com.example.petu.feature.finance.data.model.Category
import com.example.petu.feature.finance.data.model.CategoryRule
import com.example.petu.feature.finance.data.model.CategorySource
import com.example.petu.feature.finance.domain.ai.FinancePrompts
import com.example.petu.feature.finance.domain.ai.FinanceTasks
import com.example.petu.feature.finance.domain.repository.FinanceRepository
import com.example.petu.feature.finance.data.model.Txn
import com.example.petu.feature.finance.data.model.Direction
import com.example.petu.feature.finance.data.db.FinanceDatabase
import com.example.petu.feature.finance.domain.rules.AnalysisRules
import com.example.petu.feature.finance.domain.rules.RuleAnalysisService
import com.example.petu.feature.finance.domain.ingestion.RawMessage
import com.example.petu.feature.finance.domain.parsing.TemplateParser
import com.example.petu.feature.finance.domain.currency.CurrencyConverter
import androidx.room.withTransaction
import java.time.ZoneId
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class FinanceLocalAiWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val llmService: LlmService,
    private val repository: FinanceRepository,
    private val ruleAnalyzer: RuleAnalysisService,
    private val currencyConverter: CurrencyConverter,
    private val db: FinanceDatabase,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        ensureNotificationChannel()
        val txnId = inputData.getLong(FinanceLocalAiScheduler.KEY_TXN_ID, 0)
        val jobId = inputData.getString(FinanceLocalAiScheduler.KEY_JOB_ID).orEmpty()
        if (txnId <= 0 || jobId.isBlank()) return Result.failure()

        val original = repository.getTxnById(txnId) ?: return Result.success()
        if (original.aiJobId != jobId) return Result.success()
        val modelId = original.aiModelId?.takeIf { it.isNotBlank() } ?: return Result.success()
        val message = original.sourceMessageBody?.takeIf { it.isNotBlank() } ?: return Result.success()

        setForeground(foregroundInfo(txnId, original.merchant.ifBlank { "transaction" }))
        val claimed = updateCurrent(txnId, jobId) { latest ->
            latest.copy(
                aiAnalysisStatus = FinanceLocalAiScheduler.STATUS_RUNNING,
                aiAnalysisError = null,
            )
        } ?: return Result.success()

        val pinnedRules = AnalysisRules.decodeAll(claimed.analysisRuleJson)
        if (pinnedRules.isNotEmpty()) {
            val raw = RawMessage(
                sourceId = claimed.sourceId.orEmpty(),
                sender = claimed.sourceSender.orEmpty(),
                body = message,
                postedAt = claimed.occurredAt,
            )
            val parsed = AnalysisRules.effective(pinnedRules).fold(TemplateParser.parse(raw)) { value, rule ->
                AnalysisRules.applyParsing(rule, raw, value) ?: value
            }
            return when (val result = ruleAnalyzer.analyzeAll(pinnedRules, raw, parsed, modelId)) {
                is AppResult.Failure -> recordFailure(txnId, jobId, result.error)
                is AppResult.Success -> {
                    val value = result.value
                    val category = value.category?.let(AnalysisRules::category)
                    // Fields outside remembered rules keep the ordinary enrichment path.
                    val defaultTitle = if (value.title == null) llmService.executeWithModelId(
                        modelId = modelId, task = FinanceTasks.extractTitle,
                        system = FinancePrompts.extractTitleSystem(),
                        parts = listOf(LlmPart.Text("Original transaction message:\n$message\nParsed merchant: ${claimed.merchant}")),
                    ) else null
                    val defaultCategory = if (category == null && claimed.categorySource != CategorySource.USER &&
                        claimed.category == Category.OTHER && !hasCategoryRule(claimed)
                    ) llmService.executeWithModelId(
                        modelId = modelId, task = FinanceTasks.categorize,
                        system = FinancePrompts.categorizeSystem(),
                        parts = listOf(LlmPart.Text("Original transaction message:\n$message\nParsed merchant: ${claimed.merchant}")),
                    ) else null
                    val accountError = permanentAccountError(defaultTitle, defaultCategory)
                    if (accountError != null) return recordFailure(txnId, jobId, accountError)
                    val enrichedTitle = (defaultTitle as? AppResult.Success)?.value?.title?.trim()?.takeIf { it.isNotBlank() }
                    val enrichedCategory = (defaultCategory as? AppResult.Success)?.value?.category?.trim()
                        ?.let { name -> Category.entries.firstOrNull { it.name.equals(name, true) } }
                    val rawCurrency = parsed?.currency ?: claimed.sourceCurrency ?: "INR"
                    val converted = value.amountMinor?.let { amount ->
                        if (rawCurrency == "INR") amount else currencyConverter.toInr(
                            amount, rawCurrency, claimed.occurredAt.atZone(ZoneId.systemDefault()).toLocalDate(),
                        )
                    }
                    val completed = updateCurrent(txnId, jobId) { latest ->
                        latest.copy(
                            merchant = value.title ?: enrichedTitle ?: latest.merchant,
                            category = category?.first ?: enrichedCategory ?: latest.category,
                            customCategory = if (category != null) category.second else if (enrichedCategory != null) null else latest.customCategory,
                            categorySource = if (category != null) CategorySource.USER
                                else if (enrichedCategory != null) CategorySource.LLM else latest.categorySource,
                            amountMinor = converted ?: latest.amountMinor,
                            sourceCurrency = if (value.amountMinor != null) rawCurrency.takeIf { it != "INR" } else latest.sourceCurrency,
                            sourceAmountMinor = if (value.amountMinor != null) value.amountMinor.takeIf { rawCurrency != "INR" } else latest.sourceAmountMinor,
                            direction = value.direction?.let { Direction.valueOf(it) } ?: latest.direction,
                            needsReview = latest.needsReview || (value.amountMinor != null && converted == null),
                            aiAnalysisStatus = null, aiModelId = null, aiJobId = null, aiAnalysisError = null,
                        )
                    } ?: return Result.success()
                    if (enrichedCategory != null && completed.merchantNormalized.isNotBlank()) {
                        repository.upsertCategoryRule(CategoryRule(completed.merchantNormalized, enrichedCategory, CategorySource.LLM))
                    }
                    notifyCompleted(completed.merchant, completed.customCategory ?: completed.category.name, txnId)
                    Result.success()
                }
            }
        }

        val titleResult = llmService.executeWithModelId(
            modelId = modelId,
            task = FinanceTasks.extractTitle,
            system = FinancePrompts.extractTitleSystem(),
            parts = listOf(
                LlmPart.Text(
                    "Transaction message: \"$message\"\n" +
                        "A regex pass guessed the merchant/counterparty might be: \"${original.merchant}\".",
                ),
            ),
        )

        val hasCachedCategory = hasCategoryRule(original)
        val categoryResult =
            if (
                original.categorySource != CategorySource.USER &&
                original.category == Category.OTHER &&
                !hasCachedCategory
            ) {
                llmService.executeWithModelId(
                    modelId = modelId,
                    task = FinanceTasks.categorize,
                    system = FinancePrompts.categorizeSystem(),
                    parts = listOf(
                        LlmPart.Text(
                            "Merchant/transaction description (regex-guessed, may be uninformative): \"${original.merchant}\"\n" +
                                "Full original message: \"$message\"",
                        ),
                    ),
                )
            } else {
                null
            }

        val title = if (titleResult is AppResult.Success) {
            titleResult.value.title.trim().takeIf { it.isNotBlank() }
        } else {
            null
        }
        val category = if (categoryResult is AppResult.Success) {
            categoryResult.value.category
                .trim()
                .uppercase()
                .let { name -> Category.entries.firstOrNull { it.name == name } }
        } else {
            null
        }

        val accountError = permanentAccountError(titleResult, categoryResult)
        if (accountError != null || (title == null && category == null &&
            (titleResult is AppResult.Failure || categoryResult is AppResult.Failure))
        ) {
            val error = when {
                accountError != null -> accountError
                titleResult is AppResult.Failure -> titleResult.error
                categoryResult is AppResult.Failure -> categoryResult.error
                else -> AppError.Parsing("AI analysis failed")
            }
            return recordFailure(txnId, jobId, error)
        }

        val completed = updateCurrent(txnId, jobId) { latest -> latest.copy(
            merchant = title ?: latest.merchant,
            category = category ?: latest.category,
            categorySource = if (category != null) CategorySource.LLM else latest.categorySource,
            aiAnalysisStatus = null,
            aiModelId = null,
            aiJobId = null,
            aiAnalysisError = null,
        ) } ?: return Result.success()
        if (category != null && completed.merchantNormalized.isNotBlank()) {
            repository.upsertCategoryRule(
                CategoryRule(completed.merchantNormalized, category, CategorySource.LLM),
            )
        }
        notifyCompleted(completed.merchant.ifBlank { "Transaction" }, completed.category.name, txnId)
        return Result.success()
    }

    private suspend fun hasCategoryRule(txn: Txn): Boolean =
        txn.merchantNormalized.isNotBlank() &&
            (repository.getCategoryRule(txn.merchantNormalized) != null ||
                repository.getAllCategoryRulesSnapshot().any {
                    it.merchantNormalized.isNotBlank() && txn.merchantNormalized.contains(it.merchantNormalized)
                })

    /** Claim/result writes cannot race an explicit edit or backup restore. */
    private suspend fun updateCurrent(txnId: Long, jobId: String, update: (Txn) -> Txn): Txn? =
        db.withTransaction {
            val latest = repository.getTxnById(txnId) ?: return@withTransaction null
            if (latest.aiJobId != jobId || latest.aiAnalysisStatus == null) return@withTransaction null
            update(latest).also { repository.upsertTxn(it) }
        }

    private fun permanentAccountError(vararg results: AppResult<*>?): AppError.Llm.AccountAccess? =
        results.filterIsInstance<AppResult.Failure>()
            .mapNotNull { it.error as? AppError.Llm.AccountAccess }
            .firstOrNull { !it.retryable }

    private suspend fun recordFailure(txnId: Long, jobId: String, error: AppError): Result {
        val retry = runAttemptCount < MAX_RETRIES &&
            (error as? AppError.Llm.AccountAccess)?.retryable != false
        val latest = updateCurrent(txnId, jobId) {
            it.copy(
                aiAnalysisStatus = if (retry) FinanceLocalAiScheduler.STATUS_PENDING else FinanceLocalAiScheduler.STATUS_FAILED,
                aiAnalysisError = error.toUserMessage(),
            )
        } ?: return Result.success()
        if (retry) return Result.retry()
        notifyFailure(latest.merchant.ifBlank { "Transaction" }, txnId)
        return Result.failure()
    }

    private fun ensureNotificationChannel() {
        val channel = NotificationChannelCompat.Builder(
            FinanceLocalAiScheduler.CHANNEL_ID,
            NotificationManager.IMPORTANCE_DEFAULT,
        ).setName(FinanceLocalAiScheduler.CHANNEL_NAME).build()
        NotificationManagerCompat.from(applicationContext).createNotificationChannel(channel)
    }

    private fun foregroundInfo(txnId: Long, title: String): ForegroundInfo {
        val notification = NotificationCompat.Builder(applicationContext, FinanceLocalAiScheduler.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_sync_noanim)
            .setContentTitle("Analyzing transaction")
            .setContentText(title)
            .setContentIntent(transactionContentIntent(txnId))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
        return ForegroundInfo(
            foregroundNotificationId(txnId),
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )
    }

    private fun notifyCompleted(title: String, category: String, txnId: Long) {
        if (!canNotify()) return
        val displayCategory = category.lowercase().replace('_', ' ')
        val notification = NotificationCompat.Builder(applicationContext, FinanceLocalAiScheduler.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_more)
            .setContentTitle("Transaction analyzed")
            .setContentText(title + " · " + displayCategory)
            .setContentIntent(transactionContentIntent(txnId))
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(applicationContext)
                .notify(resultNotificationId(txnId), notification)
        } catch (_: SecurityException) {
            // Best-effort completion/failure notification; durable transaction state is already saved.
        }
    }

    private fun notifyFailure(title: String, txnId: Long) {
        if (!canNotify()) return
        val notification = NotificationCompat.Builder(applicationContext, FinanceLocalAiScheduler.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle("Transaction analysis needs attention")
            .setContentText(title + " couldn't be analyzed. Tap to review and retry.")
            .setContentIntent(transactionContentIntent(txnId))
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(applicationContext)
                .notify(resultNotificationId(txnId), notification)
        } catch (_: SecurityException) {
            // Best-effort failure notification; failed state remains visible in-app.
        }
    }

    private fun transactionContentIntent(txnId: Long) = PetuDeepLinks.notificationPendingIntent(
        context = applicationContext,
        uri = Uri.parse("petu://finance/transaction?txnId=$txnId"),
        requestCode = resultNotificationId(txnId),
    )

    private fun foregroundNotificationId(txnId: Long): Int =
        300_000 + ((txnId.hashCode() and 0x7fffffff) % 90_000)

    private fun resultNotificationId(txnId: Long): Int =
        400_000 + ((txnId.hashCode() and 0x7fffffff) % 90_000)

    private fun canNotify(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    private companion object { const val MAX_RETRIES = 2 }
}
