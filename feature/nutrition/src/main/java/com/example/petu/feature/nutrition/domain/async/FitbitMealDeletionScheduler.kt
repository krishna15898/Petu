package com.example.petu.feature.nutrition.domain.async

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.petu.core.ui.feedback.ActionFeedback
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class FitbitMealDeletionScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val feedback: ActionFeedback,
) {
    fun enqueue(logId: Long) {
        try {
            val request = OneTimeWorkRequestBuilder<FitbitMealDeletionWorker>()
                .setInputData(Data.Builder().putLong(KEY_LOG_ID, logId).build())
                .setBackoffCriteria(BackoffPolicy.LINEAR, 10, TimeUnit.SECONDS)
                .build()
            // Independent of a screen/ViewModel; WorkManager retains the ID across restarts.
            WorkManager.getInstance(context).enqueueUniqueWork(
                "nutrition.fitbit-delete.$logId", ExistingWorkPolicy.KEEP, request,
            )
        } catch (_: Exception) {
            feedback.show(FAILURE_MESSAGE)
        }
    }

    companion object {
        const val KEY_LOG_ID = "fitbit_log_id"
        const val FAILURE_MESSAGE = "Couldn't delete this meal from Fitbit."
    }
}
