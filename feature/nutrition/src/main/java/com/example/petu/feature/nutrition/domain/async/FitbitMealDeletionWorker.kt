package com.example.petu.feature.nutrition.domain.async

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.petu.core.integrations.fitbit.FitbitAuthRepository
import com.example.petu.core.ui.feedback.ActionFeedback
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

@HiltWorker
class FitbitMealDeletionWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val fitbit: FitbitAuthRepository,
    private val feedback: ActionFeedback,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val logId = inputData.getLong(FitbitMealDeletionScheduler.KEY_LOG_ID, 0)
        if (logId <= 0) return Result.failure()
        // One initial request and at most three retries, including a bounded hung request.
        if (runAttemptCount > MAX_RETRIES) return fail()
        val deleted = try {
            withTimeoutOrNull(30_000) {
                if (fitbit.getAccessToken().isNullOrBlank()) false
                else fitbit.deleteFoodLog(logId).isSuccess
            } ?: false
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            false
        }
        return when {
            deleted -> Result.success()
            runAttemptCount < MAX_RETRIES -> Result.retry()
            else -> fail()
        }
    }

    private fun fail(): Result {
        feedback.show(FitbitMealDeletionScheduler.FAILURE_MESSAGE)
        return Result.failure()
    }

    private companion object {
        const val MAX_RETRIES = 3
    }
}
