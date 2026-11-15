package com.mrperfectlyfine.petu.feature.nutrition.domain.async

import android.content.Context
import com.mrperfectlyfine.petu.feature.nutrition.data.db.LoggedMealDao
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.mrperfectlyfine.petu.core.integrations.googlehealth.GoogleHealthAuthRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull

@androidx.annotation.Keep
@HiltWorker
class GoogleHealthMealDeletionWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val fitbit: GoogleHealthAuthRepository,
    private val feedback: GoogleHealthCleanupFeedback,
    private val meals: LoggedMealDao,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        // Retire old WorkManager requests without consuming the durable deletion outbox.
        if (fitbit.isSyncDisabled) return Result.success()
        val logId = inputData.getString(GoogleHealthMealDeletionScheduler.KEY_LOG_ID) ?: return Result.failure()
        if (runCatching { com.mrperfectlyfine.petu.core.integrations.googlehealth.HealthFoodResource.owner(logId) }.isFailure) return Result.failure()
        val durable = inputData.getBoolean(GoogleHealthMealDeletionScheduler.KEY_OUTBOX, false)
        // New work requires the retained intent. Retired work cannot send again after
        // a process stop between retiring the outbox and committing the worker result.
        if (durable && meals.fitbitDeletionAttempts(logId) == null) return Result.success()
        if (durable) {
            // Count before sending, so process death/re-enqueue cannot reset the bound.
            if (meals.claimGoogleHealthDeletionAttempt(logId) != 1) return fail(logId, true)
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
                if (durable) meals.retireGoogleHealthDeletion(logId)
                Result.success()
            }
            canRetry -> Result.retry()
            else -> fail(logId, durable)
        }
    }

    private suspend fun fail(logId: String, durable: Boolean): Result {
        feedback.record(logId)
        if (durable) meals.retireGoogleHealthDeletion(logId)
        return Result.failure()
    }

    private companion object {
        const val MAX_RETRIES = 3
    }
}
