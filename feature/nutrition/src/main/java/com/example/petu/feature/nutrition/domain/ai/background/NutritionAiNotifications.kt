package com.example.petu.feature.nutrition.domain.ai.background

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.ForegroundInfo
import com.example.petu.feature.nutrition.data.model.LoggedMeal
import kotlin.math.roundToInt

object NutritionAiNotifications {
    const val CHANNEL_ID = "nutrition.ai-analysis"
    const val CHANNEL_NAME = "Meal analysis"
    const val CHANNEL_IMPORTANCE = NotificationManager.IMPORTANCE_DEFAULT

    const val PROCESSING_CHANNEL_ID = "nutrition.ai-processing"
    const val PROCESSING_CHANNEL_NAME = "Meal analysis progress"
    const val PROCESSING_CHANNEL_IMPORTANCE = NotificationManager.IMPORTANCE_LOW

    fun foregroundInfo(context: Context, job: PendingMealAnalysis): ForegroundInfo {
        val notification = NotificationCompat.Builder(context, PROCESSING_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("Analyzing meal locally")
            .setContentText(job.description.take(80))
            .setProgress(0, 0, true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
        return ForegroundInfo(
            notificationId(job.id),
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )
    }

    fun notifyCompleted(context: Context, meal: LoggedMeal, jobId: String) {
        if (!canPost(context)) return
        val calories = meal.nutrients.firstOrNull { it.name.equals("Calories", true) }?.amount?.roundToInt() ?: 0
        val protein = meal.nutrients.firstOrNull { it.name.equals("Protein", true) }?.amount?.roundToInt() ?: 0
        val carbs = meal.nutrients.firstOrNull { it.name.equals("Carbohydrates", true) }?.amount?.roundToInt() ?: 0
        val fat = meal.nutrients.firstOrNull { it.name.equals("Fat", true) }?.amount?.roundToInt() ?: 0
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(meal.foodName)
            .setContentText("${calories} kcal · ${protein}g protein · ${carbs}g carbs · ${fat}g fat")
            .setAutoCancel(true)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(notificationId(jobId), notification)
        }
    }

    fun cancelProcessing(context: Context, jobId: String) {
        runCatching { NotificationManagerCompat.from(context).cancel(notificationId(jobId)) }
    }

    private fun notificationId(jobId: String): Int = 31_000 + (jobId.hashCode() and 0x0FFF)

    private fun canPost(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
}
