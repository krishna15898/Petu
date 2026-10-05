package com.example.petu.feature.nutrition.domain.async

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.pm.PackageManager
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

    override suspend fun doWork(): Result {
        val mealId = inputData.getLong(NutritionLocalAnalysisScheduler.KEY_MEAL_ID, 0)
        val jobId = inputData.getString(NutritionLocalAnalysisScheduler.KEY_JOB_ID).orEmpty()
        if (mealId <= 0 || jobId.isBlank()) return Result.failure()

        ensureNotificationChannel()
        val current = mealLogger.getMealById(mealId) ?: return Result.success()
        if (current.analysisJobId != jobId) return Result.success()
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
                if (runAttemptCount < MAX_RETRIES) {
                    mealLogger.updateMeal(latest.copy(
                        analysisStatus = NutritionLocalAnalysisScheduler.STATUS_PENDING,
                        analysisError = message,
                    ))
                    Result.retry()
                } else {
                    mealLogger.updateMeal(latest.copy(
                        analysisStatus = NutritionLocalAnalysisScheduler.STATUS_FAILED,
                        analysisError = message,
                    ))
                    notifyFailure(latest.foodName, mealId)
                    Result.failure()
                }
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
        val builder = NotificationCompat.Builder(applicationContext, NutritionLocalAnalysisScheduler.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_sync_noanim)
            .setContentTitle("Analyzing meal")
            .setContentText(title)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
        notificationTapIntent(mealId)?.let(builder::setContentIntent)
        val notification = builder.build()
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
        val builder = NotificationCompat.Builder(applicationContext, NutritionLocalAnalysisScheduler.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_more)
            .setContentTitle("Meal analyzed: " + meal.foodName)
            .setContentText(calories.toString() + " kcal · " + protein + "g protein · " + carbs + "g carbs · " + fat + "g fat")
            .setAutoCancel(true)
        notificationTapIntent(meal.id)?.let(builder::setContentIntent)
        val notification = builder.build()
        try {
            NotificationManagerCompat.from(applicationContext).notify(resultNotificationId(meal.id), notification)
        } catch (_: SecurityException) {
            // Best-effort completion notification; durable meal state is already saved.
        }
    }

    private fun notifyFailure(title: String, mealId: Long) {
        if (!canNotify()) return
        val builder = NotificationCompat.Builder(applicationContext, NutritionLocalAnalysisScheduler.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle("Meal analysis needs attention")
            .setContentText(title + " couldn't be analyzed. Open Nutrition to retry.")
            .setAutoCancel(true)
        notificationTapIntent(mealId)?.let(builder::setContentIntent)
        val notification = builder.build()
        try {
            NotificationManagerCompat.from(applicationContext).notify(resultNotificationId(mealId), notification)
        } catch (_: SecurityException) {
            // Best-effort failure notification; failed state remains visible in-app.
        }
    }

    private fun foregroundNotificationId(mealId: Long): Int =
        100_000 + ((mealId.hashCode() and 0x7fffffff) % 90_000)

    private fun notificationTapIntent(mealId: Long): PendingIntent? {
        val launchIntent = applicationContext.packageManager
            .getLaunchIntentForPackage(applicationContext.packageName)
            ?: return null
        launchIntent
            .setAction(applicationContext.packageName + ".OPEN_NOTIFICATION.TARGET_NUTRITION_MEAL." + mealId)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(NotificationNavigationContract.EXTRA_TARGET, NotificationNavigationContract.TARGET_NUTRITION_MEAL)
            .putExtra(NotificationNavigationContract.EXTRA_ENTITY_ID, mealId)
        return PendingIntent.getActivity(
            applicationContext,
            resultNotificationId(mealId),
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun resultNotificationId(mealId: Long): Int =
        200_000 + ((mealId.hashCode() and 0x7fffffff) % 90_000)

    private fun canNotify(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    private companion object { const val MAX_RETRIES = 2 }
}
