package com.mrperfectlyfine.petu.feature.nutrition.domain.async

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/** WorkManager stores class names. Finish old work without ever calling the retired Fitbit API. */
@androidx.annotation.Keep
@HiltWorker
class FitbitMealDeletionWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val feedback: GoogleHealthCleanupFeedback,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val id = inputData.getLong("fitbit_log_id", 0)
        if (id > 0) feedback.record("legacy-fitbit-$id")
        // Legacy outbox IDs remain in their historical table, not reinterpreted as new API IDs.
        return Result.failure()
    }
}
