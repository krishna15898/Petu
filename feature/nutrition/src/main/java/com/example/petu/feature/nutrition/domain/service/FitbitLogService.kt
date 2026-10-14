package com.example.petu.feature.nutrition.domain.service

import com.example.petu.core.integrations.fitbit.FitbitAuthRepository
import com.example.petu.core.integrations.fitbit.FitbitFoodLogEntry
import com.example.petu.feature.nutrition.data.model.LoggedMeal
import com.example.petu.feature.nutrition.domain.repository.MealLogger
import javax.inject.Inject
import javax.inject.Singleton
import com.example.petu.core.ui.feedback.ActionFeedback
import com.example.petu.core.backup.BackupStateGate
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID

@Singleton
class FitbitLogService @Inject constructor(
    private val fitbitAuthRepository: FitbitAuthRepository,
    private val mealLogger: MealLogger,
    private val feedback: ActionFeedback,
    private val backupStateGate: BackupStateGate,
) {
    private val active = MutableStateFlow<Set<String>>(emptySet())
    val activeAttempts = active.asStateFlow()

    suspend fun isConnected(): Boolean = !fitbitAuthRepository.getAccessToken().isNullOrBlank()

    // Claim before token lookup/Room writes, while the UI may still allow another tap.
    private val activeMeals = java.util.concurrent.ConcurrentHashMap.newKeySet<Long>()

    suspend fun logMealToFitbitIfConnected(meal: LoggedMeal) {
        if (!activeMeals.add(meal.id)) return
        try {
            syncAdmittedMeal(meal)
        } finally {
            activeMeals.remove(meal.id)
        }
    }

    private suspend fun syncAdmittedMeal(meal: LoggedMeal) {
        val token = fitbitAuthRepository.getAccessToken()
        if (token.isNullOrBlank() && meal.fitbitLogId == null && meal.fitbitSyncError == null) return
        val admitted = backupStateGate.withStableState {
            val current = mealLogger.getMealById(meal.id)
            // Sync metadata/photo/link changes do not change the food payload. A new
            // food/date edit or restore must still fence the old response.
            if (current == null || current.copy(
                    fitbitLogId = meal.fitbitLogId, imageFileName = meal.imageFileName,
                    fitbitSyncError = meal.fitbitSyncError, fitbitSyncAttemptId = meal.fitbitSyncAttemptId,
                ) != meal) null
            else {
                val generation = backupStateGate.captureCommandGeneration()
                val attempt = current.copy(fitbitSyncAttemptId = UUID.randomUUID().toString(), fitbitSyncError = PENDING_MESSAGE)
                mealLogger.updateMeal(attempt)
                attempt to generation
            }
        } ?: return
        val (attempt, generation) = admitted
        val id = checkNotNull(attempt.fitbitSyncAttemptId)
        active.update { it + id }
        suspend fun finish(result: Result<*>) {
            val changed = backupStateGate.withCommandGeneration(generation) {
                backupStateGate.withStableState {
                    val latest = mealLogger.getMealById(attempt.id) ?: return@withStableState false
                    if (latest.fitbitSyncAttemptId != id || latest.copy(
                            imageFileName = attempt.imageFileName, fitbitLogId = attempt.fitbitLogId,
                        ) != attempt) return@withStableState false
                    mealLogger.updateMeal(latest.copy(
                        fitbitSyncError = if (result.isFailure) FAILURE_MESSAGE else null,
                        fitbitSyncAttemptId = if (result.isFailure) id else null,
                    ))
                    true
                }
            }
            if (changed && result.isFailure) feedback.show(FAILURE_MESSAGE)
        }
        try {
            if (token.isNullOrBlank()) {
                finish(Result.failure<Unit>(IllegalStateException("Reconnect Fitbit")))
            } else if (attempt.fitbitLogId != null) {
                finish(fitbitAuthRepository.updateFoodLog(attempt.fitbitLogId, attempt.toFitbitFoodLogEntry()))
            } else {
                currentCoroutineContext().ensureActive()
                // Preserve late remote IDs even after local deletion/caller cancellation.
                withContext(NonCancellable) {
                    val result = fitbitAuthRepository.logFood(attempt.toFitbitFoodLogEntry())
                    result.getOrNull()?.let { logId ->
                        backupStateGate.withCommandGeneration(generation) {
                            mealLogger.attachFitbitLogOrQueueCleanup(attempt.id, logId)
                        }
                    }
                    finish(result)
                }
            }
        } finally {
            // If interrupted, the durable pending message remains an explicit retry.
            active.update { it - id }
        }
    }

    suspend fun updateMealOnFitbitIfConnected(meal: LoggedMeal) {
        if (meal.fitbitLogId != null) logMealToFitbitIfConnected(meal)
    }

    private fun LoggedMeal.toFitbitFoodLogEntry() = FitbitFoodLogEntry(
        foodName = foodName,
        timestampMillis = timestamp,
        nutrients = nutrients.associate { it.name to it.amount },
    )

    companion object {
        const val PENDING_MESSAGE = "Fitbit sync didn't finish. Retry to sync the saved meal."
        const val FAILURE_MESSAGE = "Couldn't sync this meal with Fitbit. Your change is saved on this device. Try again or reconnect Fitbit in Settings."
    }
}
