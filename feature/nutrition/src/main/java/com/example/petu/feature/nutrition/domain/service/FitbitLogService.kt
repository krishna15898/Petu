package com.example.petu.feature.nutrition.domain.service

import com.example.petu.core.integrations.fitbit.FitbitAuthRepository
import com.example.petu.core.integrations.fitbit.FitbitFoodLogEntry
import com.example.petu.core.integrations.fitbit.FitbitServiceRetiredException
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
import kotlinx.coroutines.sync.withLock

@Singleton
class FitbitLogService @Inject constructor(
    private val fitbitAuthRepository: FitbitAuthRepository,
    private val mealLogger: MealLogger,
    private val feedback: ActionFeedback,
    private val backupStateGate: BackupStateGate,
) {
    private val active = MutableStateFlow<Set<String>>(emptySet())
    val activeAttempts = active.asStateFlow()

    fun observeLinked() = fitbitAuthRepository.observeLinked()

    suspend fun isConnected(): Boolean = !fitbitAuthRepository.getAccessToken().isNullOrBlank()

    // Serialize only admission here. A newer saved edit receives its own durable
    // handle immediately, then waits for the previous request for this meal.
    private val inFlight = java.util.concurrent.ConcurrentHashMap<String, LoggedMeal>()
    private val admission = kotlinx.coroutines.sync.Mutex()
    private val requests = java.util.concurrent.ConcurrentHashMap<Long, kotlinx.coroutines.sync.Mutex>()

    // Foreground save screens own their qualified result message; background work
    // and explicit Retry use this service's app-wide failure feedback.
    suspend fun logMealToFitbitIfConnected(meal: LoggedMeal, emitFailureFeedback: Boolean = true) {
        val admitted = admission.withLock {
            val token = fitbitAuthRepository.getAccessToken()
            if (token.isNullOrBlank() && meal.fitbitLogId == null && meal.fitbitSyncError == null)
                return@withLock null
            val saved = backupStateGate.withStableState {
                val current = mealLogger.getMealById(meal.id)
                // Match the attempt metadata as well as the food payload: a second
                // tap carrying the pre-admission snapshot must not claim it again.
                if (current == null || current.copy(
                        fitbitLogId = meal.fitbitLogId, imageFileName = meal.imageFileName,
                    ) != meal) null
                else {
                    val running = current.fitbitSyncAttemptId?.let { inFlight[it] }
                    if (running != null && current.foodName == running.foodName &&
                        current.timestamp == running.timestamp && current.nutrients == running.nutrients)
                        return@withStableState null
                    val generation = backupStateGate.captureCommandGeneration()
                    val attempt = current.copy(fitbitSyncAttemptId = UUID.randomUUID().toString(), fitbitSyncError = PENDING_MESSAGE)
                    mealLogger.updateMeal(attempt)
                    attempt to generation
                }
            } ?: return@withLock null
            inFlight[checkNotNull(saved.first.fitbitSyncAttemptId)] = saved.first
            active.update { it + checkNotNull(saved.first.fitbitSyncAttemptId) }
            Triple(saved.first, saved.second, token)
        } ?: return
        val (attempt, generation, token) = admitted
        val id = checkNotNull(attempt.fitbitSyncAttemptId)
        suspend fun finish(result: Result<*>) {
            val failureMessage = (result.exceptionOrNull() as? FitbitServiceRetiredException)?.message ?: FAILURE_MESSAGE
            val changed = backupStateGate.withCommandGeneration(generation) {
                backupStateGate.withStableState {
                    val latest = mealLogger.getMealById(attempt.id) ?: return@withStableState false
                    if (latest.fitbitSyncAttemptId != id || latest.copy(
                            imageFileName = attempt.imageFileName, fitbitLogId = attempt.fitbitLogId,
                        ) != attempt) return@withStableState false
                    mealLogger.updateMeal(latest.copy(
                        fitbitSyncError = if (result.isFailure) failureMessage else null,
                        fitbitSyncAttemptId = if (result.isFailure) id else null,
                    ))
                    true
                }
            }
            if (changed && result.isFailure && emitFailureFeedback) feedback.show(failureMessage)
        }
        try {
            requests.computeIfAbsent(meal.id) { kotlinx.coroutines.sync.Mutex() }.withLock {
                val latest = backupStateGate.withCommandGeneration(generation) {
                    backupStateGate.withStableState {
                        mealLogger.getMealById(attempt.id)?.takeIf { current ->
                            current.copy(imageFileName = attempt.imageFileName, fitbitLogId = attempt.fitbitLogId) == attempt
                        }
                    }
                } ?: return@withLock
                // Re-read the link after the preceding request. Fitbit's edit API
                // cannot replace a food name/date/macros, so full edits delete then
                // create, retaining the confirmed remote state between requests.
                val linkedAttempt = attempt.copy(fitbitLogId = latest.fitbitLogId)
                if (token.isNullOrBlank()) {
                    finish(Result.failure<Unit>(IllegalStateException("Reconnect Fitbit")))
                } else {
                    currentCoroutineContext().ensureActive()
                    // Finish confirmed side effects even if the screen/job is cancelled.
                    // Each HTTP request is bounded by the client's request timeout.
                    withContext(NonCancellable) {
                        linkedAttempt.fitbitLogId?.let { oldId ->
                            val removed = fitbitAuthRepository.deleteFoodLog(oldId)
                            if (removed.isFailure) {
                                finish(removed)
                                return@withContext
                            }
                            backupStateGate.withCommandGeneration(generation) {
                                mealLogger.clearDeletedFitbitLog(attempt.id, oldId)
                            }
                        }
                        val stillCurrent = backupStateGate.withCommandGeneration(generation) {
                            backupStateGate.withStableState {
                                mealLogger.getMealById(attempt.id)?.let { current ->
                                    current.fitbitLogId == null && current.copy(
                                        imageFileName = attempt.imageFileName, fitbitLogId = attempt.fitbitLogId,
                                    ) == attempt
                                } == true
                            }
                        }
                        if (!stillCurrent) return@withContext
                        val result = fitbitAuthRepository.logFood(linkedAttempt.toFitbitFoodLogEntry())
                        result.getOrNull()?.let { logId ->
                            backupStateGate.withCommandGeneration(generation) {
                                mealLogger.attachFitbitLogOrQueueCleanup(attempt.id, logId)
                            }
                        }
                        finish(result)
                    }
                }
            }
        } finally {
            // If interrupted, the durable pending message remains an explicit retry.
            inFlight.remove(id)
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
        const val SYNC_NEEDS_ATTENTION = "Meal saved; Fitbit sync needs attention"
        const val PENDING_MESSAGE = "Fitbit sync didn't finish. Retry to sync the saved meal."
        const val FAILURE_MESSAGE = "Couldn't sync this meal with Fitbit. Your change is saved on this device. Try again or reconnect Fitbit in Settings."
    }
}
