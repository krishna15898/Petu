package com.example.petu.feature.nutrition.domain.async

import android.content.Context
import com.example.petu.feature.nutrition.data.db.LoggedMealDao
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
    private val meals: LoggedMealDao,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val logId = inputData.getLong(FitbitMealDeletionScheduler.KEY_LOG_ID, 0)
        if (logId <= 0) return Result.failure()
        val durable = inputData.getBoolean(FitbitMealDeletionScheduler.KEY_OUTBOX, false)
        // New work requires the retained intent. Retired work cannot send again after
        // a process stop between retiring the outbox and committing the worker result.
        if (durable && meals.fitbitDeletionAttempts(logId) == null) return Result.success()
        if (durable) {
            // Count before sending, so process death/re-enqueue cannot reset the bound.
            if (meals.claimFitbitDeletionAttempt(logId) != 1) return fail(logId, true)
        } else if (runAttemptCount > MAX_RETRIES) return fail(logId, false)
        // Input without KEY_OUTBOX is already-durable work from earlier app versions.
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
        val canRetry = if (durable) (meals.fitbitDeletionAttempts(logId) ?: 4) < 4
            else runAttemptCount < MAX_RETRIES
        return when {
            deleted -> {
                if (durable) meals.retireFitbitDeletion(logId)
                Result.success()
            }
            canRetry -> Result.retry()
            else -> fail(logId, durable)
        }
    }

    private suspend fun fail(logId: Long, durable: Boolean): Result {
        if (durable) meals.retireFitbitDeletion(logId)
        feedback.show(FitbitMealDeletionScheduler.FAILURE_MESSAGE)
        return Result.failure()
    }

    private companion object {
        const val MAX_RETRIES = 3
    }
}
