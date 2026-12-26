package com.mrperfectlyfine.petu.feature.nutrition.domain.async

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.content.pm.PackageManager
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
import com.mrperfectlyfine.petu.core.ai.catalog.ModelCatalog
import com.mrperfectlyfine.petu.core.ai.provider.LlmPart
import com.mrperfectlyfine.petu.core.ai.task.LlmService
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.backup.BackupStateException
import com.mrperfectlyfine.petu.core.common.AppResult
import com.mrperfectlyfine.petu.core.common.toUserMessage
import com.mrperfectlyfine.petu.core.miniapp.PetuDeepLinks
import com.mrperfectlyfine.petu.feature.nutrition.data.model.LoggedMeal
import com.mrperfectlyfine.petu.feature.nutrition.data.model.MealInputContext
import com.mrperfectlyfine.petu.feature.nutrition.domain.ai.NutritionPrompts
import com.mrperfectlyfine.petu.feature.nutrition.domain.ai.NutritionResultNormalizer
import com.mrperfectlyfine.petu.feature.nutrition.domain.ai.NutritionTasks
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.ImagePersistor
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.MealLogger
import com.mrperfectlyfine.petu.feature.nutrition.domain.service.GoogleHealthLogService
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import com.mrperfectlyfine.petu.feature.nutrition.data.dto.ParsedNutritionResponse
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlin.math.roundToInt
import com.mrperfectlyfine.petu.feature.nutrition.domain.async.NutritionLocalAnalysisScheduler.Companion.foregroundNotificationId
import com.mrperfectlyfine.petu.feature.nutrition.domain.async.NutritionLocalAnalysisScheduler.Companion.resultNotificationId

@HiltWorker
class NutritionLocalAnalysisWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val llmService: LlmService,
    private val mealLogger: MealLogger,
    private val imagePersistor: ImagePersistor,
    private val fitbitLogService: GoogleHealthLogService,
    private val backupStateGate: BackupStateGate,
) : CoroutineWorker(context, params) {

    private var claimedGeneration: Long? = null

    override suspend fun doWork(): Result {
        claimedGeneration = null
        return runAnalysisSafely()
    }

    private suspend fun runAnalysisSafely(): Result = try {
        analyze()
    } catch (cancelled: kotlinx.coroutines.CancellationException) {
        throw cancelled
    } catch (_: BackupStateException) {
        Result.failure()
    } catch (_: Exception) {
        val mealId = inputData.getLong(NutritionLocalAnalysisScheduler.KEY_MEAL_ID, 0)
        val jobId = inputData.getString(NutritionLocalAnalysisScheduler.KEY_JOB_ID)
        try {
            if (claimedGeneration != null) backupStateGate.withStableState(claimedGeneration) {
                val latest = mealLogger.getMealById(mealId)
                if (latest != null && latest.analysisJobId == jobId && latest.analysisStatus in setOf(
                        NutritionLocalAnalysisScheduler.STATUS_PENDING, NutritionLocalAnalysisScheduler.STATUS_RUNNING)) {
                    latest.copy(analysisStatus = NutritionLocalAnalysisScheduler.STATUS_FAILED,
                        analysisError = "Couldn't analyze this meal. Please try again.")
                        .also { mealLogger.updateMeal(it); notifyFailure(it.foodName, mealId) }
                } else null
            }
        } catch (_: BackupStateException) {
            // Recovery owns the durable state; no second status mutation is allowed.
        }
        Result.failure()
    }

    private data class SavedInput(val meal: LoggedMeal, val text: String?, val image: ByteArray?, val generation: Long)

    private suspend fun analyze(): Result {
        val mealId = inputData.getLong(NutritionLocalAnalysisScheduler.KEY_MEAL_ID, 0)
        val jobId = inputData.getString(NutritionLocalAnalysisScheduler.KEY_JOB_ID).orEmpty()
        if (mealId <= 0 || jobId.isBlank()) return Result.failure()

        ensureNotificationChannel()
        var missingInput = false
        // Restored work can start while its contributor still owns restore. Wait for
        // admission, then claim fresh input; UI command capture must not reject it early.
        val input = backupStateGate.withStableState {
            val generation = backupStateGate.state.value.generation
            claimedGeneration = generation
            val current = mealLogger.getMealById(mealId) ?: return@withStableState null
            if (current.analysisJobId != jobId || current.analysisStatus !in setOf(
                    NutritionLocalAnalysisScheduler.STATUS_PENDING, NutritionLocalAnalysisScheduler.STATUS_RUNNING)) return@withStableState null
            val modelId = current.analysisModelId?.takeIf { it.isNotBlank() } ?: return@withStableState null
            val text = current.analysisInputText?.takeIf { it.isNotBlank() }
            val usesPhoto = if (current.analysisEditInstruction != null) {
                ModelCatalog.find(modelId)?.supportsVision == true
            } else text == null
            val image = current.imageFileName?.takeIf { usesPhoto }
                ?.let(imagePersistor::getImageFile)?.let { file ->
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { file.readBytes() }
                }
            if (text == null && image == null && current.analysisEditInstruction.isNullOrBlank()) {
                mealLogger.updateMeal(current.copy(
                    analysisStatus = NutritionLocalAnalysisScheduler.STATUS_FAILED,
                    analysisError = "The saved meal input is no longer available.",
                ))
                missingInput = true
                return@withStableState null
            }
            mealLogger.updateMeal(current.copy(
                analysisStatus = NutritionLocalAnalysisScheduler.STATUS_RUNNING,
                analysisError = null,
            ))
            SavedInput(current, text, image, generation)
        } ?: return if (missingInput) Result.failure() else Result.success()

        return backupStateGate.withCommandGeneration(input.generation) {
            analyzeClaimedInput(input, mealId, jobId)
        }
    }

    private suspend fun analyzeClaimedInput(input: SavedInput, mealId: Long, jobId: String): Result {
        val admitted = backupStateGate.withStableState {
            val latest = mealLogger.getMealById(mealId)
            if (latest?.analysisJobId != jobId || latest.analysisStatus != NutritionLocalAnalysisScheduler.STATUS_RUNNING) {
                false
            } else {
                setForeground(foregroundInfo(mealId, input.meal.foodName, input.meal.analysisEditInstruction != null))
                true
            }
        }
        if (!admitted) return Result.success()
        val edit = input.meal.analysisEditInstruction
        val task = when { edit != null -> NutritionTasks.editWithAi; input.text != null -> NutritionTasks.analyzeText; else -> NutritionTasks.analyzeImage }
        val parts: List<LlmPart> = when {
            edit != null -> buildList {
                val draft = input.text ?: Json.encodeToString(ParsedNutritionResponse(input.meal.foodName, input.meal.nutrients))
                add(LlmPart.Text(NutritionPrompts.editWithAiUser(draft, edit, input.meal.originalContext)))
                input.image?.let { add(LlmPart.Image(it)) }
            }
            input.text != null -> listOf(LlmPart.Text(input.text))
            else -> buildList {
                input.meal.originalContext?.description?.let {
                    add(LlmPart.Text("Meal description: " + Json.encodeToString(it)))
                }
                add(LlmPart.Image(checkNotNull(input.image)))
            }
        }
        return when (val result = llmService.executeWithModelId(
            modelId = checkNotNull(input.meal.analysisModelId), task = task, parts = parts,
        )) {
            is AppResult.Success -> {
                val normalized = NutritionResultNormalizer.normalize(result.value)
                val completed = backupStateGate.withStableState {
                    val latest = mealLogger.getMealById(mealId) ?: return@withStableState null
                    if (latest.analysisJobId != jobId || latest.analysisStatus !in setOf(
                            NutritionLocalAnalysisScheduler.STATUS_PENDING, NutritionLocalAnalysisScheduler.STATUS_RUNNING)) return@withStableState null
                    val needsGoogleHealth = !fitbitLogService.isSyncDisabled && (latest.googleHealthLogName != null || latest.fitbitSyncError != null || fitbitLogService.isConnected())
                    latest.copy(
                        foodName = normalized.foodName.ifBlank { input.text ?: "Analyzed meal" },
                        nutrients = normalized.nutrients,
                        analysisStatus = null, analysisInputText = null, analysisModelId = null,
                        analysisJobId = null, analysisError = null, analysisEditInstruction = null,
                        originalContext = latest.originalContext ?: input.text
                            ?.takeIf { edit == null }?.let { MealInputContext(description = it) },
                        fitbitSyncError = if (fitbitLogService.isSyncDisabled) latest.fitbitSyncError else if (needsGoogleHealth) com.mrperfectlyfine.petu.feature.nutrition.domain.service.GoogleHealthLogService.PENDING_MESSAGE else null,
                        fitbitSyncAttemptId = if (fitbitLogService.isSyncDisabled) latest.fitbitSyncAttemptId else if (needsGoogleHealth) java.util.UUID.randomUUID().toString() else null,
                    ).also { mealLogger.updateMeal(it) }
                } ?: return Result.success()
                fitbitLogService.logMealToGoogleHealthIfConnected(completed, emitFailureFeedback = false)
                backupStateGate.withStableState {
                    val latest = mealLogger.getMealById(mealId)
                    if (latest != null && latest.copy(googleHealthLogName = completed.googleHealthLogName,
                            fitbitLogId = completed.fitbitLogId,
                            googleHealthWriteState = completed.googleHealthWriteState,
                            googleHealthOperationName = completed.googleHealthOperationName,
                            fitbitSyncError = completed.fitbitSyncError, fitbitSyncAttemptId = completed.fitbitSyncAttemptId) == completed) {
                        notifyCompleted(latest)
                    }
                }
                Result.success()
            }
            is AppResult.Failure -> {
                backupStateGate.withStableState {
                    val latest = mealLogger.getMealById(mealId) ?: return@withStableState null
                    if (latest.analysisJobId != jobId || latest.analysisStatus !in setOf(
                            NutritionLocalAnalysisScheduler.STATUS_PENDING, NutritionLocalAnalysisScheduler.STATUS_RUNNING)) return@withStableState null
                    latest.copy(analysisStatus = NutritionLocalAnalysisScheduler.STATUS_FAILED,
                        analysisError = result.error.toUserMessage()).also { mealLogger.updateMeal(it); notifyFailure(it.foodName, mealId) }
                } ?: return Result.success()
                Result.failure()
            }
        }
    }

    private fun ensureNotificationChannel() {
        val channel = NotificationChannelCompat.Builder(
            NutritionLocalAnalysisScheduler.CHANNEL_ID,
            NotificationManager.IMPORTANCE_DEFAULT,
        ).setName(NutritionLocalAnalysisScheduler.CHANNEL_NAME).build()
        NotificationManagerCompat.from(applicationContext).createNotificationChannel(channel)
    }

    private fun foregroundInfo(mealId: Long, title: String, editing: Boolean): ForegroundInfo {
        val notification = NotificationCompat.Builder(applicationContext, NutritionLocalAnalysisScheduler.CHANNEL_ID)
            .setSmallIcon(com.mrperfectlyfine.petu.core.common.R.drawable.ic_petu_notification)
            .setContentTitle(if (editing) "Editing meal" else "Analyzing meal")
            .setContentText(title)
            .setContentIntent(mealContentIntent(mealId))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
        return ForegroundInfo(
            foregroundNotificationId(mealId),
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )
    }

    private fun notifyCompleted(meal: LoggedMeal) {
        if (!canNotify()) return
        val calories = meal.nutrients.firstOrNull { it.name.equals("Calories", true) }?.amount?.roundToInt() ?: 0
        val protein = meal.nutrients.firstOrNull { it.name.equals("Protein", true) }?.amount?.roundToInt() ?: 0
        val carbs = meal.nutrients.firstOrNull { it.name.equals("Carbohydrates", true) }?.amount?.roundToInt() ?: 0
        val fat = meal.nutrients.firstOrNull { it.name.equals("Fat", true) }?.amount?.roundToInt() ?: 0
        val notification = NotificationCompat.Builder(applicationContext, NutritionLocalAnalysisScheduler.CHANNEL_ID)
            .setSmallIcon(com.mrperfectlyfine.petu.core.common.R.drawable.ic_petu_notification)
            .setContentTitle("Meal analyzed: " + meal.foodName)
            .setContentText(calories.toString() + " kcal · " + protein + "g protein · " + carbs + "g carbs · " + fat + "g fat")
            .setContentIntent(mealContentIntent(meal.id))
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(applicationContext).notify(resultNotificationId(meal.id), notification)
        } catch (_: SecurityException) {
            // Best-effort completion notification; durable meal state is already saved.
        }
    }

    private fun notifyFailure(title: String, mealId: Long) {
        if (!canNotify()) return
        val notification = NotificationCompat.Builder(applicationContext, NutritionLocalAnalysisScheduler.CHANNEL_ID)
            .setSmallIcon(com.mrperfectlyfine.petu.core.common.R.drawable.ic_petu_notification)
            .setContentTitle("Meal analysis needs attention")
            .setContentText(title + " couldn't be analyzed. Tap to review and retry.")
            .setContentIntent(mealContentIntent(mealId))
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(applicationContext).notify(resultNotificationId(mealId), notification)
        } catch (_: SecurityException) {
            // Best-effort failure notification; failed state remains visible in-app.
        }
    }

    private fun mealContentIntent(mealId: Long) = PetuDeepLinks.notificationPendingIntent(
        context = applicationContext,
        uri = Uri.parse("petu://nutrition/meal?mealId=$mealId"),
        requestCode = resultNotificationId(mealId),
    )

    private fun canNotify(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

}
