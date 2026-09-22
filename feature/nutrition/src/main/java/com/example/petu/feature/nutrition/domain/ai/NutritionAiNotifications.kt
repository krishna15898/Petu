package com.example.petu.feature.nutrition.domain.ai

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.petu.feature.nutrition.data.model.LoggedMeal
import kotlin.math.roundToInt

object NutritionAiNotifications {
    const val CHANNEL_ID = "nutrition.ai_analysis"
    const val CHANNEL_NAME = "Meal analysis"
    const val CHANNEL_IMPORTANCE = NotificationManager.IMPORTANCE_DEFAULT
    const val CHANNEL_DESCRIPTION = "Background local-AI meal analysis results"

    fun ensureChannel(context: Context) {
        val channel = NotificationChannelCompat.Builder(CHANNEL_ID, CHANNEL_IMPORTANCE)
            .setName(CHANNEL_NAME)
            .setDescription(CHANNEL_DESCRIPTION)
            .build()
        NotificationManagerCompat.from(context).createNotificationChannel(channel)
    }

    fun foreground(context: Context, meal: LoggedMeal): Notification =
        NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("Analyzing meal locally")
            .setContentText(meal.foodName.take(80))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(0, 0, true)
            .build()

    fun showCompleted(context: Context, meal: LoggedMeal) {
        val calories = meal.nutrients.firstOrNull { it.name.equals("Calories", true) }?.amount?.roundToInt()
        val protein = meal.nutrients.firstOrNull { it.name.equals("Protein", true) }?.amount?.roundToInt()
        val carbs = meal.nutrients.firstOrNull { it.name.equals("Carbohydrates", true) }?.amount?.roundToInt()
        val fat = meal.nutrients.firstOrNull { it.name.equals("Fat", true) }?.amount?.roundToInt()
        val summary = buildList {
            calories?.let { add("$it kcal") }
            protein?.let { add("${it}g protein") }
            carbs?.let { add("${it}g carbs") }
            fat?.let { add("${it}g fat") }
        }.joinToString(" · ").ifBlank { "Nutrition is ready in Petu." }

        show(
            context = context,
            id = completedNotificationId(meal.id),
            title = "${meal.foodName} analyzed",
            text = summary,
            success = true,
        )
    }

    fun showFailed(context: Context, meal: LoggedMeal) {
        show(
            context = context,
            id = completedNotificationId(meal.id),
            title = "Meal analysis needs attention",
            text = meal.analysisError ?: "Open Petu to retry this meal.",
            success = false,
        )
    }

    private fun show(context: Context, id: Int, title: String, text: String, success: Boolean) {
        if (!canPost(context)) return
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(if (success) android.R.drawable.stat_notify_sync_noanim else android.R.drawable.stat_notify_error)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(id, notification) }
    }

    fun canPost(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    fun foregroundNotificationId(mealId: Long): Int = 51_000 + (mealId % 8_000).toInt()
    private fun completedNotificationId(mealId: Long): Int = 61_000 + (mealId % 8_000).toInt()
}
