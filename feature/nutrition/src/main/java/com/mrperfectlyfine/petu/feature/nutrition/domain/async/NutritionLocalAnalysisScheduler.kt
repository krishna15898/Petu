package com.mrperfectlyfine.petu.feature.nutrition.domain.async

import android.content.Context
import androidx.core.app.NotificationManagerCompat
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.MealLogger
import dagger.hilt.android.qualifiers.ApplicationContext
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NutritionLocalAnalysisScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val mealLogger: MealLogger,
    private val backupStateGate: BackupStateGate,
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
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(uniqueName(mealId, jobId), ExistingWorkPolicy.KEEP, request)
    }

    fun cancel(mealId: Long, jobId: String?) {
        if (!jobId.isNullOrBlank()) {
            WorkManager.getInstance(context).cancelUniqueWork(uniqueName(mealId, jobId))
        }
        // Remove both notifications even for a completed/failed meal with no live job.
        NotificationManagerCompat.from(context).apply {
            cancel(foregroundNotificationId(mealId))
            cancel(resultNotificationId(mealId))
        }
    }

    suspend fun resumeRestoredPending() = backupStateGate.withStableState {
        mealLogger.getPendingAnalysisMealsSnapshot()
            .filter { it.analysisStatus in setOf(STATUS_PENDING, STATUS_RUNNING) }
            .forEach { snapshot ->
                val meal = mealLogger.getMealById(snapshot.id) ?: return@forEach
                if (meal.analysisStatus !in setOf(STATUS_PENDING, STATUS_RUNNING)) return@forEach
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
        internal fun foregroundNotificationId(mealId: Long): Int =
            100_000 + ((mealId.hashCode() and 0x7fffffff) % 90_000)
        internal fun resultNotificationId(mealId: Long): Int =
            200_000 + ((mealId.hashCode() and 0x7fffffff) % 90_000)
    }
}
