package com.example.petu.feature.nutrition.domain.async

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
import com.example.petu.core.ai.provider.LlmPart
import com.example.petu.core.ai.task.LlmService
import com.example.petu.core.common.AppResult
import com.example.petu.core.common.toUserMessage
import com.example.petu.core.miniapp.PetuDeepLinks
import com.example.petu.feature.nutrition.data.model.LoggedMeal
import com.example.petu.feature.nutrition.domain.ai.NutritionPrompts
import com.example.petu.feature.nutrition.domain.ai.NutritionResultNormalizer
import com.example.petu.feature.nutrition.domain.ai.NutritionTasks
import com.example.petu.feature.nutrition.domain.repository.ImagePersistor
import com.example.petu.feature.nutrition.domain.repository.MealLogger
import com.example.petu.feature.nutrition.domain.service.FitbitLogService
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlin.math.roundToInt

@HiltWorker
class NutritionLocalAnalysisWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val llmService: LlmService,
    private val mealLogger: MealLogger,
    private val imagePersistor: ImagePersistor,
    private val fitbitLogService: FitbitLogService,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = try {
        analyze()
    } catch (cancelled: kotlinx.coroutines.CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        val mealId = inputData.getLong(NutritionLocalAnalysisScheduler.KEY_MEAL_ID, 0)
        val jobId = inputData.getString(NutritionLocalAnalysisScheduler.KEY_JOB_ID)
        val latest = mealLogger.getMealById(mealId)
        if (latest != null && latest.analysisJobId == jobId && latest.analysisStatus in setOf(
                NutritionLocalAnalysisScheduler.STATUS_PENDING, NutritionLocalAnalysisScheduler.STATUS_RUNNING)) {
            mealLogger.updateMeal(latest.copy(analysisStatus = NutritionLocalAnalysisScheduler.STATUS_FAILED,
                analysisError = "Couldn't analyze this meal. Please try again."))
            notifyFailure(latest.foodName, mealId)
        }
        Result.failure()
    }

    private suspend fun analyze(): Result {
        val mealId = inputData.getLong(NutritionLocalAnalysisScheduler.KEY_MEAL_ID, 0)
        val jobId = inputData.getString(NutritionLocalAnalysisScheduler.KEY_JOB_ID).orEmpty()
        if (mealId <= 0 || jobId.isBlank()) return Result.failure()

        ensureNotificationChannel()
        val current = mealLogger.getMealById(mealId) ?: return Result.success()
        if (current.analysisJobId != jobId || current.analysisStatus !in setOf(NutritionLocalAnalysisScheduler.STATUS_PENDING, NutritionLocalAnalysisScheduler.STATUS_RUNNING)) return Result.success()
        val modelId = current.analysisModelId?.takeIf { it.isNotBlank() } ?: return Result.success()
        val textInput = current.analysisInputText?.takeIf { it.isNotBlank() }
        val imageFile = current.imageFileName?.let(imagePersistor::getImageFile)

        if (textInput == null && imageFile == null) {
            mealLogger.updateMeal(
                current.copy(
                    analysisStatus = NutritionLocalAnalysisScheduler.STATUS_FAILED,
                    analysisError = "The saved meal input is no longer available.",
                ),
            )
            return Result.failure()
        }

        setForeground(foregroundInfo(mealId, current.foodName))
        mealLogger.updateMeal(current.copy(
            analysisStatus = NutritionLocalAnalysisScheduler.STATUS_RUNNING,
            analysisError = null,
        ))

        val task = if (textInput != null) NutritionTasks.analyzeText else NutritionTasks.analyzeImage
        val system = if (textInput != null) NutritionPrompts.analyzeTextSystem() else NutritionPrompts.analyzeImageSystem()
        val parts = if (textInput != null) {
            listOf(LlmPart.Text(textInput))
        } else {
            listOf(LlmPart.Image(checkNotNull(imageFile).readBytes()))
        }

        return when (val result = llmService.executeWithModelId(
            modelId = modelId,
            task = task,
            system = system,
            parts = parts,
        )) {
            is AppResult.Success -> {
                val normalized = NutritionResultNormalizer.normalize(result.value)
                val latest = mealLogger.getMealById(mealId) ?: return Result.success()
                if (latest.analysisJobId != jobId) return Result.success()
                val completed = latest.copy(
                    foodName = normalized.foodName.ifBlank { textInput ?: "Analyzed meal" },
                    nutrients = normalized.nutrients,
                    analysisStatus = null,
                    analysisInputText = null,
                    analysisModelId = null,
                    analysisJobId = null,
                    analysisError = null,
                )
                mealLogger.updateMeal(completed)
                fitbitLogService.logMealToFitbitIfConnected(completed)
                notifyCompleted(completed)
                Result.success()
            }
            is AppResult.Failure -> {
                val latest = mealLogger.getMealById(mealId) ?: return Result.success()
                if (latest.analysisJobId != jobId) return Result.success()
                val message = result.error.toUserMessage()
                mealLogger.updateMeal(latest.copy(
                    analysisStatus = NutritionLocalAnalysisScheduler.STATUS_FAILED,
                    analysisError = message,
                ))
                notifyFailure(latest.foodName, mealId)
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

    private fun foregroundInfo(mealId: Long, title: String): ForegroundInfo {
        val notification = NotificationCompat.Builder(applicationContext, NutritionLocalAnalysisScheduler.CHANNEL_ID)
            .setSmallIcon(com.example.petu.core.common.R.drawable.ic_petu_notification)
            .setContentTitle("Analyzing meal")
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
            .setSmallIcon(com.example.petu.core.common.R.drawable.ic_petu_notification)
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
            .setSmallIcon(com.example.petu.core.common.R.drawable.ic_petu_notification)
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

    private fun foregroundNotificationId(mealId: Long): Int =
        100_000 + ((mealId.hashCode() and 0x7fffffff) % 90_000)

    private fun resultNotificationId(mealId: Long): Int =
        200_000 + ((mealId.hashCode() and 0x7fffffff) % 90_000)

    private fun canNotify(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

}
