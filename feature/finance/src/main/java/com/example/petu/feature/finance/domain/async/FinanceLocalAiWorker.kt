package com.example.petu.feature.finance.domain.async

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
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
import com.example.petu.core.common.AppResult
import com.example.petu.core.common.NotificationNavigationContract
import com.example.petu.core.common.toUserMessage
import com.example.petu.feature.finance.data.model.Category
import com.example.petu.feature.finance.data.model.CategoryRule
import com.example.petu.feature.finance.data.model.CategorySource
import com.example.petu.feature.finance.domain.ai.FinancePrompts
import com.example.petu.feature.finance.domain.ai.FinanceTasks
import com.example.petu.feature.finance.domain.repository.FinanceRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class FinanceLocalAiWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val llmService: LlmService,
    private val repository: FinanceRepository,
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
        repository.upsertTxn(
            original.copy(
                aiAnalysisStatus = FinanceLocalAiScheduler.STATUS_RUNNING,
                aiAnalysisError = null,
            ),
        )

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

        val hasCachedCategory =
            original.merchantNormalized.isNotBlank() &&
                (
                    repository.getCategoryRule(original.merchantNormalized) != null ||
                        repository.getAllCategoryRulesSnapshot().any { rule ->
                            rule.merchantNormalized.isNotBlank() &&
                                original.merchantNormalized.contains(rule.merchantNormalized)
                        }
                    )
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

        if (title == null && category == null &&
            (titleResult is AppResult.Failure || categoryResult is AppResult.Failure)
        ) {
            val error = when {
                titleResult is AppResult.Failure -> titleResult.error.toUserMessage()
                categoryResult is AppResult.Failure -> categoryResult.error.toUserMessage()
                else -> "Local analysis failed"
            }
            val latest = repository.getTxnById(txnId) ?: return Result.success()
            if (latest.aiJobId != jobId) return Result.success()
            if (runAttemptCount < MAX_RETRIES) {
                repository.upsertTxn(
                    latest.copy(
                        aiAnalysisStatus = FinanceLocalAiScheduler.STATUS_PENDING,
                        aiAnalysisError = error,
                    ),
                )
                return Result.retry()
            }
            repository.upsertTxn(
                latest.copy(
                    aiAnalysisStatus = FinanceLocalAiScheduler.STATUS_FAILED,
                    aiAnalysisError = error,
                ),
            )
            notifyFailure(latest.merchant.ifBlank { "Transaction" }, txnId)
            return Result.failure()
        }

        val latest = repository.getTxnById(txnId) ?: return Result.success()
        if (latest.aiAnalysisStatus == null || latest.aiJobId != jobId) return Result.success()

        val completed = latest.copy(
            merchant = title ?: latest.merchant,
            category = category ?: latest.category,
            categorySource = if (category != null) CategorySource.LLM else latest.categorySource,
            aiAnalysisStatus = null,
            aiModelId = null,
            aiJobId = null,
            aiAnalysisError = null,
        )
        repository.upsertTxn(completed)
        if (category != null && completed.merchantNormalized.isNotBlank()) {
            repository.upsertCategoryRule(
                CategoryRule(completed.merchantNormalized, category, CategorySource.LLM),
            )
        }
        notifyCompleted(completed.merchant.ifBlank { "Transaction" }, completed.category.name, txnId)
        return Result.success()
    }

    private fun ensureNotificationChannel() {
        val channel = NotificationChannelCompat.Builder(
            FinanceLocalAiScheduler.CHANNEL_ID,
            NotificationManager.IMPORTANCE_DEFAULT,
        ).setName(FinanceLocalAiScheduler.CHANNEL_NAME).build()
        NotificationManagerCompat.from(applicationContext).createNotificationChannel(channel)
    }

    private fun foregroundInfo(txnId: Long, title: String): ForegroundInfo {
        val builder = NotificationCompat.Builder(applicationContext, FinanceLocalAiScheduler.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_sync_noanim)
            .setContentTitle("Analyzing transaction locally")
            .setContentText(title)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
        notificationTapIntent(txnId)?.let(builder::setContentIntent)
        val notification = builder.build()
        return ForegroundInfo(
            foregroundNotificationId(txnId),
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )
    }

    private fun notifyCompleted(title: String, category: String, txnId: Long) {
        if (!canNotify()) return
        val displayCategory = category.lowercase().replace('_', ' ')
        val builder = NotificationCompat.Builder(applicationContext, FinanceLocalAiScheduler.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_more)
            .setContentTitle("Transaction analyzed")
            .setContentText(title + " · " + displayCategory)
            .setAutoCancel(true)
        notificationTapIntent(txnId)?.let(builder::setContentIntent)
        val notification = builder.build()
        try {
            NotificationManagerCompat.from(applicationContext)
                .notify(resultNotificationId(txnId), notification)
        } catch (_: SecurityException) {
            // Best-effort completion/failure notification; durable transaction state is already saved.
        }
    }

    private fun notifyFailure(title: String, txnId: Long) {
        if (!canNotify()) return
        val builder = NotificationCompat.Builder(applicationContext, FinanceLocalAiScheduler.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle("Transaction analysis needs attention")
            .setContentText(title + " couldn't be analyzed locally. Open Spends to retry.")
            .setAutoCancel(true)
        notificationTapIntent(txnId)?.let(builder::setContentIntent)
        val notification = builder.build()
        try {
            NotificationManagerCompat.from(applicationContext)
                .notify(resultNotificationId(txnId), notification)
        } catch (_: SecurityException) {
            // Best-effort failure notification; failed state remains visible in-app.
        }
    }

    private fun foregroundNotificationId(txnId: Long): Int =
        300_000 + ((txnId.hashCode() and 0x7fffffff) % 90_000)

    private fun notificationTapIntent(txnId: Long): PendingIntent? {
        val launchIntent = applicationContext.packageManager
            .getLaunchIntentForPackage(applicationContext.packageName)
            ?: return null
        launchIntent
            .setAction(applicationContext.packageName + ".OPEN_NOTIFICATION.TARGET_FINANCE_TRANSACTION." + txnId)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(NotificationNavigationContract.EXTRA_TARGET, NotificationNavigationContract.TARGET_FINANCE_TRANSACTION)
            .putExtra(NotificationNavigationContract.EXTRA_ENTITY_ID, txnId)
        return PendingIntent.getActivity(
            applicationContext,
            resultNotificationId(txnId),
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun resultNotificationId(txnId: Long): Int =
        400_000 + ((txnId.hashCode() and 0x7fffffff) % 90_000)

    private fun canNotify(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    private companion object { const val MAX_RETRIES = 2 }
}
