package com.example.petu.feature.nutrition.domain.async

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.petu.feature.nutrition.domain.repository.MealLogger
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NutritionLocalAnalysisScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val mealLogger: MealLogger,
) {
    fun newJobId(): String = UUID.randomUUID().toString()

    fun enqueue(mealId: Long, jobId: String) {
        val request = OneTimeWorkRequestBuilder<NutritionLocalAnalysisWorker>()
            .setInputData(
                Data.Builder()
                    .putLong(KEY_MEAL_ID, mealId)
                    .putString(KEY_JOB_ID, jobId)
                    .build(),
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(uniqueName(mealId, jobId), ExistingWorkPolicy.KEEP, request)
    }

    fun cancel(mealId: Long, jobId: String?) {
        if (jobId.isNullOrBlank()) return
        WorkManager.getInstance(context).cancelUniqueWork(uniqueName(mealId, jobId))
    }

    suspend fun resumeRestoredPending() {
        mealLogger.getPendingAnalysisMealsSnapshot()
            .filter { it.analysisStatus in setOf(STATUS_PENDING, STATUS_RUNNING, STATUS_FAILED) }
            .forEach { meal ->
                val jobId = meal.analysisJobId ?: newJobId().also { fresh ->
                    mealLogger.updateMeal(meal.copy(analysisJobId = fresh, analysisStatus = STATUS_PENDING))
                }
                enqueue(meal.id, jobId)
            }
    }

    companion object {
        const val KEY_MEAL_ID = "meal_id"
        const val KEY_JOB_ID = "job_id"
        const val STATUS_PENDING = "PENDING"
        const val STATUS_RUNNING = "RUNNING"
        const val STATUS_FAILED = "FAILED"
        const val CHANNEL_ID = "nutrition.analysis"
        const val CHANNEL_NAME = "Meal analysis"
        fun uniqueName(mealId: Long, jobId: String) = "nutrition.local-analysis.$mealId.$jobId"
    }
}
