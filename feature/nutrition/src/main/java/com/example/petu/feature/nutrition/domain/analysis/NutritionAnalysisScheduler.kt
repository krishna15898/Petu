package com.example.petu.feature.nutrition.domain.analysis

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.petu.feature.nutrition.domain.repository.MealLogger
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NutritionAnalysisScheduler @Inject constructor(
    @param:ApplicationContext context: Context,
    private val mealLogger: MealLogger,
) {
    private val workManager = WorkManager.getInstance(context)

    fun enqueue(mealId: Long, replace: Boolean = false) {
        val request = OneTimeWorkRequestBuilder<NutritionTextAnalysisWorker>()
            .setInputData(workDataOf(NutritionTextAnalysisWorker.KEY_MEAL_ID to mealId))
            .build()
        workManager.enqueueUniqueWork(
            workName(mealId),
            if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
            request,
        )
    }

    suspend fun reschedulePending() {
        mealLogger.getPendingAnalysisMeals().forEach { enqueue(it.id) }
    }

    fun retry(mealId: Long) = enqueue(mealId, replace = true)

    private fun workName(mealId: Long): String = "nutrition.local-analysis.$mealId"
}
