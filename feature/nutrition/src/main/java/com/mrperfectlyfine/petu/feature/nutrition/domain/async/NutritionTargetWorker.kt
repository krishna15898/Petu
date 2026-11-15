package com.mrperfectlyfine.petu.feature.nutrition.domain.async

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.ServiceInfo
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.mrperfectlyfine.petu.core.ai.provider.LlmPart
import com.mrperfectlyfine.petu.core.ai.task.LlmService
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.backup.BackupStateException
import com.mrperfectlyfine.petu.core.common.AppResult
import com.mrperfectlyfine.petu.core.common.toUserMessage
import com.mrperfectlyfine.petu.feature.nutrition.data.model.NutritionTarget
import com.mrperfectlyfine.petu.feature.nutrition.data.model.TargetCalculationProfile
import com.mrperfectlyfine.petu.feature.nutrition.domain.ai.NutritionPrompts
import com.mrperfectlyfine.petu.feature.nutrition.domain.ai.NutritionTasks
import com.mrperfectlyfine.petu.feature.nutrition.domain.model.Nutrients
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json

@HiltWorker
class NutritionTargetWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val llm: LlmService,
    private val jobs: NutritionTargetJobs,
    private val gate: BackupStateGate,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val id = inputData.getString(NutritionTargetScheduler.KEY_JOB_ID) ?: return Result.failure()
        var generation: Long? = null
        try {
            generation = gate.captureCommandGeneration()
            val job = jobs.claim(id, generation) ?: return Result.success()
            val manager = applicationContext.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "Nutrition targets", NotificationManager.IMPORTANCE_LOW))
            val foregroundId = 400_000 + ((id.hashCode() and 0x7fffffff) % 90_000)
            setForeground(ForegroundInfo(foregroundId,
                notification("Calculating nutrition targets", "You can keep using Petu or close the app.", true),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC))
            val profile = Json.decodeFromString<TargetCalculationProfile>(job.profileJson)
            val result = llm.executeWithModelId(job.modelId, NutritionTasks.computeTargets,
                NutritionPrompts.computeTargetsSystem(), listOf(LlmPart.Text(NutritionPrompts.computeTargetsUser(
                    weight = profile.weight, height = profile.height, age = profile.age, gender = profile.gender,
                    activityLevel = profile.activityLevel, goal = profile.goal))))
            when (result) {
                is AppResult.Success -> {
                    val targets = result.value.targets
                    if (targets.isEmpty() || targets.map { it.name }.distinct().size != targets.size ||
                        targets.any { it.name !in Nutrients.defaultUnits || !it.amount.isFinite() || it.amount < 0 }) {
                        jobs.fail(id, "AI returned invalid targets. Your current targets were kept. Retry or edit them manually.", generation)
                    } else jobs.complete(id, targets.map { NutritionTarget(it.name, it.amount) }, generation)
                }
                is AppResult.Failure -> jobs.fail(id, result.error.toUserMessage(), generation)
            }
            notifyResult(id, generation)
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: BackupStateException) { return Result.success() }
        catch (_: Exception) {
            if (generation != null) try {
                jobs.fail(id, "Couldn't calculate targets. Your current targets were kept. Retry when ready.", generation)
                notifyResult(id, generation)
            } catch (_: BackupStateException) { /* Restored state owns the result. */ }
        }
        // Provider failures remain durable and require explicit Retry.
        return Result.success()
    }

    private fun notification(title: String, text: String, ongoing: Boolean): android.app.Notification {
        val builder = NotificationCompat.Builder(applicationContext, CHANNEL)
            .setSmallIcon(com.mrperfectlyfine.petu.core.common.R.drawable.ic_petu_notification)
            .setContentTitle(title).setContentText(text).setOngoing(ongoing)
            .setOnlyAlertOnce(true).setAutoCancel(!ongoing)
        applicationContext.packageManager.getLaunchIntentForPackage(applicationContext.packageName)?.let { launch ->
            builder.setContentIntent(PendingIntent.getActivity(applicationContext, 392701, launch,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
        }
        return builder.build()
    }

    private suspend fun notifyResult(id: String, generation: Long) = gate.withStableState(generation) {
        val current = jobs.snapshot()?.takeIf { it.jobId == id } ?: return@withStableState
        val success = current.status == "SUCCEEDED"
        if (!success && current.status != "FAILED") return@withStableState
        val manager = NotificationManagerCompat.from(applicationContext)
        if (manager.areNotificationsEnabled()) try {
            manager.notify(392701, notification(if (success) "Nutrition targets updated" else "Nutrition targets need attention",
                if (success) "AI estimates are for reference, not medical advice." else "Your current targets were kept. Open Nutrition Targets to retry.", false))
        } catch (_: SecurityException) { /* Saved state remains available without notification permission. */ }
    }

    companion object { const val CHANNEL = "nutrition.targets" }
}
