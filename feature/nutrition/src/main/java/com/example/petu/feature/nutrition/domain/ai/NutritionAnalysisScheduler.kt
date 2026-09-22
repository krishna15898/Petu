package com.example.petu.feature.nutrition.domain.ai

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NutritionAnalysisScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    fun enqueue(mealId: Long, replace: Boolean = false) {
        if (mealId <= 0L) return
        val request = OneTimeWorkRequestBuilder<NutritionMealAnalysisWorker>()
            .setInputData(workDataOf(NutritionMealAnalysisWorker.KEY_MEAL_ID to mealId))
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            uniqueName(mealId),
            if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
            request,
        )
    }

    fun cancel(mealId: Long) {
        WorkManager.getInstance(context).cancelUniqueWork(uniqueName(mealId))
    }

    private fun uniqueName(mealId: Long): String = "nutrition.meal-analysis.$mealId"
}
