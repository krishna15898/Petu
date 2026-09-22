package com.example.petu.feature.nutrition.domain.analysis

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.petu.feature.nutrition.data.model.LoggedMeal
import kotlin.math.roundToInt

object NutritionAnalysisNotifications {
    const val CHANNEL_ID = "nutrition.analysis"
    const val CHANNEL_NAME = "Meal analysis"
    const val CHANNEL_IMPORTANCE = NotificationManager.IMPORTANCE_DEFAULT
    const val CHANNEL_DESCRIPTION = "Completed background nutrition analysis"

    fun showCompleted(context: Context, meal: LoggedMeal) {
        if (!canPost(context)) return

        val calories = meal.nutrients
            .firstOrNull { it.name.equals("Calories", ignoreCase = true) }
            ?.amount
            ?.roundToInt()
        val protein = meal.nutrients
            .firstOrNull { it.name.equals("Protein", ignoreCase = true) }
            ?.amount
            ?.roundToInt()

        val summary = buildString {
            if (calories != null) append("$calories kcal")
            if (protein != null) {
                if (isNotEmpty()) append(" · ")
                append("$protein g protein")
            }
            if (isEmpty()) append("Nutrition is ready")
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(meal.foodName.ifBlank { "Meal analyzed" })
            .setContentText(summary)
            .setStyle(NotificationCompat.BigTextStyle().bigText(summary))
            .setAutoCancel(true)
            .build()

        runCatching {
            NotificationManagerCompat.from(context)
                .notify((NOTIFICATION_ID_BASE + (meal.id % 10_000)).toInt(), notification)
        }
    }

    private fun canPost(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED

    private const val NOTIFICATION_ID_BASE = 30_000
}
