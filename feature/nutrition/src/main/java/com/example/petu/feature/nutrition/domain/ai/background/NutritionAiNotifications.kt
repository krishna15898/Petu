package com.example.petu.feature.nutrition.domain.ai.background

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

object NutritionAiNotifications {
    const val CHANNEL_ID = "nutrition.ai-analysis"
    const val CHANNEL_NAME = "Meal analysis"
    const val CHANNEL_IMPORTANCE = NotificationManager.IMPORTANCE_DEFAULT

    fun notifyCompleted(context: Context, meal: LoggedMeal) {
        if (!canPost(context)) return
        val calories = meal.nutrients.firstOrNull { it.name.equals("Calories", true) }?.amount?.roundToInt() ?: 0
        val protein = meal.nutrients.firstOrNull { it.name.equals("Protein", true) }?.amount?.roundToInt() ?: 0
        val carbs = meal.nutrients.firstOrNull { it.name.equals("Carbohydrates", true) }?.amount?.roundToInt() ?: 0
        val fat = meal.nutrients.firstOrNull { it.name.equals("Fat", true) }?.amount?.roundToInt() ?: 0
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(meal.foodName)
            .setContentText("$calories kcal · ${protein}g protein · ${carbs}g carbs · ${fat}g fat")
            .setAutoCancel(true)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(meal.id.hashCode(), notification)
        }
    }

    private fun canPost(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
}
