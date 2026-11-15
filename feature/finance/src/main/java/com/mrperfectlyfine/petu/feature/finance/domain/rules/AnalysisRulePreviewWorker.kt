package com.mrperfectlyfine.petu.feature.finance.domain.rules

import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.net.Uri
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.ExistingWorkPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.mrperfectlyfine.petu.core.ai.task.LocalAiExecutionPolicy
import com.mrperfectlyfine.petu.core.common.AppResult
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.backup.BackupStateException
import androidx.room.withTransaction
import com.mrperfectlyfine.petu.core.common.toUserMessage
import com.mrperfectlyfine.petu.core.miniapp.PetuDeepLinks
import com.mrperfectlyfine.petu.feature.finance.data.db.FinanceDatabase
import com.mrperfectlyfine.petu.feature.finance.data.model.AnalysisRule
import com.mrperfectlyfine.petu.feature.finance.data.model.AnalysisRulePreview
import com.mrperfectlyfine.petu.feature.finance.domain.ai.FinanceTasks
import com.mrperfectlyfine.petu.feature.finance.domain.async.FinanceLocalAiScheduler
import com.mrperfectlyfine.petu.feature.finance.domain.ingestion.RawMessage
import com.mrperfectlyfine.petu.feature.finance.domain.parsing.TemplateParser
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import java.util.UUID
import javax.inject.Inject

class AnalysisRulePreviewScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val db: FinanceDatabase,
    private val policy: LocalAiExecutionPolicy,
    private val backupGate: BackupStateGate,
) {
    suspend fun enqueue(rule: AnalysisRule): String {
        AnalysisRules.validate(rule)
        val message = rule.exampleRawMessage()
        require(AnalysisRules.matches(rule.copy(enabled = true), message, TemplateParser.parse(message))) {
            "The example doesn't match this rule. Update the matching format or example."
        }
        val modelId = policy.readyModelId(FinanceTasks.analyzeRule)
        require(modelId != null) { "Download your selected local model in AI Models to test this prompt." }
        val id = UUID.randomUUID().toString()
        backupGate.withStableState {
            db.analysisRuleDao().clearPreviews()
            db.analysisRuleDao().upsertPreview(AnalysisRulePreview(
                id = id,
                ruleJson = AnalysisRules.encode(rule),
                modelId = modelId,
                postedAtEpochMs = message.postedAt.toEpochMilli(),
            ))
            WorkManager.getInstance(context).enqueueUniqueWork(
                "finance.rule-preview",
                ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<AnalysisRulePreviewWorker>()
                    .setInputData(Data.Builder().putString("preview_id", id).build())
                    .build(),
            )
        }
        return id
    }
}

fun AnalysisRule.exampleRawMessage(postedAt: Instant = Instant.now()) = RawMessage(
    sourceId = sourceId.orEmpty(),
    sender = sender.orEmpty(),
    body = exampleMessage,
    postedAt = postedAt,
)

@HiltWorker
class AnalysisRulePreviewWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val db: FinanceDatabase,
    private val analyzer: RuleAnalysisService,
    private val backupGate: BackupStateGate,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val generation = try {
            backupGate.withStableState { backupGate.state.value.generation }
        } catch (_: BackupStateException) { return Result.failure() }
        return backupGate.withCommandGeneration(generation) {
            try { analyze() }
            catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (_: BackupStateException) { Result.failure() }
            catch (_: Exception) {
                try {
                    finishCurrent(inputData.getString("preview_id").orEmpty(), "FAILED", null,
                        "Couldn't test this prompt. Please try again.")
                    Result.failure()
                } catch (_: BackupStateException) { Result.failure() }
            }
        }
    }

    private suspend fun analyze(): Result {
        val id = inputData.getString("preview_id") ?: return Result.failure()
        val preview = backupGate.withStableState { db.analysisRuleDao().getPreview(id) } ?: return Result.success()
        val rule = AnalysisRules.decode(preview.ruleJson) ?: return Result.failure()
        if (preview.status !in setOf("PENDING", "RUNNING")) return Result.success()
        val message = rule.exampleRawMessage(Instant.ofEpochMilli(preview.postedAtEpochMs))
        val manager = NotificationManagerCompat.from(applicationContext)
        manager.createNotificationChannel(NotificationChannelCompat.Builder(
            FinanceLocalAiScheduler.CHANNEL_ID, NotificationManager.IMPORTANCE_DEFAULT,
        ).setName(FinanceLocalAiScheduler.CHANNEL_NAME).build())
        val notificationId = 500_000 + ((id.hashCode() and 0x7fffffff) % 90_000)
        setForeground(ForegroundInfo(
            notificationId,
            NotificationCompat.Builder(applicationContext, FinanceLocalAiScheduler.CHANNEL_ID)
                .setSmallIcon(com.mrperfectlyfine.petu.core.common.R.drawable.ic_petu_notification)
                .setContentTitle("Testing analysis rule")
                .setContentText(rule.name)
                .setContentIntent(PetuDeepLinks.notificationPendingIntent(
                    applicationContext,
                    Uri.Builder().scheme("petu").authority("finance").path("analysis-rules")
                        .appendQueryParameter("previewId", id).build(),
                    notificationId,
                ))
                .setOngoing(true)
                .build(),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        ))
        if (!finishCurrent(id, "RUNNING", null, null)) return Result.success()
        when (val result = analyzer.analyze(rule, message, TemplateParser.parse(message), preview.modelId)) {
            is AppResult.Success -> finishCurrent(id, "COMPLETE",
                AnalysisRules.json.encodeToString(RuleAnalysisResult.serializer(), result.value), null)
            is AppResult.Failure -> finishCurrent(id, "FAILED", null, result.error.toUserMessage())
        }
        return Result.success()
    }

    private suspend fun finishCurrent(id: String, status: String, result: String?, error: String?): Boolean =
        backupGate.withStableState {
            db.withTransaction {
                val current = db.analysisRuleDao().getPreview(id) ?: return@withTransaction false
                if (current.status !in setOf("PENDING", "RUNNING")) return@withTransaction false
                db.analysisRuleDao().finishPreview(id, status, result, error)
                true
            }
        }
}
