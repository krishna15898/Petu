package com.example.petu.feature.finance.domain.rules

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
import com.example.petu.core.ai.task.LocalAiExecutionPolicy
import com.example.petu.core.common.AppResult
import com.example.petu.core.common.toUserMessage
import com.example.petu.core.miniapp.PetuDeepLinks
import com.example.petu.feature.finance.data.db.FinanceDatabase
import com.example.petu.feature.finance.data.model.AnalysisRule
import com.example.petu.feature.finance.data.model.AnalysisRulePreview
import com.example.petu.feature.finance.domain.ai.FinanceTasks
import com.example.petu.feature.finance.domain.async.FinanceLocalAiScheduler
import com.example.petu.feature.finance.domain.ingestion.RawMessage
import com.example.petu.feature.finance.domain.parsing.TemplateParser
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
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val id = inputData.getString("preview_id") ?: return Result.failure()
        val preview = db.analysisRuleDao().getPreview(id) ?: return Result.success()
        val rule = AnalysisRules.decode(preview.ruleJson) ?: return Result.failure()
        if (preview.status !in setOf("PENDING", "RUNNING")) return Result.success()
        try {
            val message = rule.exampleRawMessage(Instant.ofEpochMilli(preview.postedAtEpochMs))
            val manager = NotificationManagerCompat.from(applicationContext)
            manager.createNotificationChannel(NotificationChannelCompat.Builder(
                FinanceLocalAiScheduler.CHANNEL_ID, NotificationManager.IMPORTANCE_DEFAULT,
            ).setName(FinanceLocalAiScheduler.CHANNEL_NAME).build())
            val notificationId = 500_000 + ((id.hashCode() and 0x7fffffff) % 90_000)
            setForeground(ForegroundInfo(
                notificationId,
                NotificationCompat.Builder(applicationContext, FinanceLocalAiScheduler.CHANNEL_ID)
                    .setSmallIcon(com.example.petu.core.common.R.drawable.ic_petu_notification)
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
            if (db.analysisRuleDao().getPreview(id) == null) return Result.success()
            db.analysisRuleDao().finishPreview(id, "RUNNING", null, null)
            when (val result = analyzer.analyze(rule, message, TemplateParser.parse(message), preview.modelId)) {
                is AppResult.Success -> db.analysisRuleDao().finishPreview(
                    id, "COMPLETE",
                    AnalysisRules.json.encodeToString(RuleAnalysisResult.serializer(), result.value), null,
                )
                is AppResult.Failure -> db.analysisRuleDao().finishPreview(id, "FAILED", null, result.error.toUserMessage())
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            db.analysisRuleDao().finishPreview(id, "FAILED", null, "Couldn't test this prompt. Please try again.")
        }
        return Result.success()
    }
}
