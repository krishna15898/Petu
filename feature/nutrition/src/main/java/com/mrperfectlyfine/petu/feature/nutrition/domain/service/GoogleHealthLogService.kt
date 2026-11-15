package com.mrperfectlyfine.petu.feature.nutrition.domain.service

import com.mrperfectlyfine.petu.core.integrations.googlehealth.GoogleHealthAuthRepository
import com.mrperfectlyfine.petu.core.integrations.googlehealth.GoogleHealthFoodLogEntry
import com.mrperfectlyfine.petu.core.integrations.googlehealth.GoogleHealthException
import com.mrperfectlyfine.petu.core.integrations.googlehealth.HealthWriteUnconfirmed
import com.mrperfectlyfine.petu.core.integrations.googlehealth.HealthNutrient
import kotlinx.coroutines.flow.first
import com.mrperfectlyfine.petu.feature.nutrition.data.model.LoggedMeal
import com.mrperfectlyfine.petu.feature.nutrition.domain.repository.MealLogger
import javax.inject.Inject
import javax.inject.Singleton
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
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
class GoogleHealthLogService @Inject constructor(
    private val fitbitAuthRepository: GoogleHealthAuthRepository,
    private val mealLogger: MealLogger,
    private val feedback: ActionFeedback,
    private val backupStateGate: BackupStateGate,
) {
    private val active = MutableStateFlow<Set<String>>(emptySet())
    val activeAttempts = active.asStateFlow()
    val isSyncDisabled: Boolean get() = fitbitAuthRepository.isSyncDisabled

    fun observeLinked() = fitbitAuthRepository.observeLinked()
    fun observeUserId() = fitbitAuthRepository.observeUserId()

    suspend fun isConnected(): Boolean = observeLinked().first()

    // Serialize only admission here. A newer saved edit receives its own durable
    // handle immediately, then waits for the previous request for this meal.
    private val inFlight = java.util.concurrent.ConcurrentHashMap<String, LoggedMeal>()
    private val admission = kotlinx.coroutines.sync.Mutex()
    private val requests = java.util.concurrent.ConcurrentHashMap<Long, kotlinx.coroutines.sync.Mutex>()

    // Foreground save screens own their qualified result message; background work
    // and explicit Retry use this service's app-wide failure feedback.
    suspend fun logMealToGoogleHealthIfConnected(meal: LoggedMeal, emitFailureFeedback: Boolean = true) {
        if (isSyncDisabled) return
        val admitted = admission.withLock {
            val accountId = observeUserId().first()
            if (accountId == null && meal.googleHealthLogName == null && meal.fitbitLogId == null && meal.fitbitSyncError == null)
                return@withLock null
            val saved = backupStateGate.withStableState {
                val current = mealLogger.getMealById(meal.id)
                // Match the attempt metadata as well as the food payload: a second
                // tap carrying the pre-admission snapshot must not claim it again.
                if (current == null || current.copy(
                        googleHealthLogName = meal.googleHealthLogName, imageFileName = meal.imageFileName,
                        googleHealthWriteState = meal.googleHealthWriteState, googleHealthOperationName = meal.googleHealthOperationName,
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
            Triple(saved.first, saved.second, accountId)
        } ?: return
        val (attempt, generation, accountId) = admitted
        val id = checkNotNull(attempt.fitbitSyncAttemptId)
        suspend fun finish(result: Result<*>) {
            val failureMessage = (result.exceptionOrNull() as? GoogleHealthException)?.message ?: FAILURE_MESSAGE
            val changed = backupStateGate.withCommandGeneration(generation) {
                backupStateGate.withStableState {
                    val latest = mealLogger.getMealById(attempt.id) ?: return@withStableState false
                    if (latest.fitbitSyncAttemptId != id || latest.copy(
                            imageFileName = attempt.imageFileName, googleHealthLogName = attempt.googleHealthLogName,
                            googleHealthWriteState = attempt.googleHealthWriteState, googleHealthOperationName = attempt.googleHealthOperationName,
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
                            current.copy(imageFileName = attempt.imageFileName, googleHealthLogName = attempt.googleHealthLogName,
                                googleHealthWriteState = attempt.googleHealthWriteState, googleHealthOperationName = attempt.googleHealthOperationName) == attempt
                        }
                    }
                } ?: return@withLock
                // Re-read the link after the preceding request. GoogleHealth's edit API
                // cannot replace a food name/date/macros, so full edits delete then
                // create, retaining the confirmed remote state between requests.
                val linkedAttempt = attempt.copy(googleHealthLogName = latest.googleHealthLogName)
                if (latest.fitbitLogId != null || latest.googleHealthWriteState != null) {
                    finish(Result.failure<Unit>(GoogleHealthException(REVIEW_MESSAGE)))
                } else if (accountId == null) {
                    finish(Result.failure<Unit>(GoogleHealthException("Reconnect Google Health in Settings to sync this meal.")))
                } else {
                    currentCoroutineContext().ensureActive()
                    // Finish confirmed side effects even if the screen/job is cancelled.
                    // Each HTTP request is bounded by the client's request timeout.
                    withContext(NonCancellable) {
                        linkedAttempt.googleHealthLogName?.let { oldId ->
                            val removed = fitbitAuthRepository.deleteFoodLog(oldId)
                            if (removed.isFailure) {
                                finish(removed)
                                return@withContext
                            }
                            backupStateGate.withCommandGeneration(generation) {
                                mealLogger.clearDeletedGoogleHealthLog(attempt.id, oldId)
                            }
                        }
                        val stillCurrent = backupStateGate.withCommandGeneration(generation) {
                            backupStateGate.withStableState {
                                mealLogger.getMealById(attempt.id)?.let { current ->
                                    current.googleHealthLogName == null && current.copy(
                                        imageFileName = attempt.imageFileName, googleHealthLogName = attempt.googleHealthLogName,
                            googleHealthWriteState = attempt.googleHealthWriteState, googleHealthOperationName = attempt.googleHealthOperationName,
                                    ) == attempt
                                } == true
                            }
                        }
                        if (!stillCurrent) return@withContext
                        val started = backupStateGate.withCommandGeneration(generation) {
                            mealLogger.updateGoogleHealthWriteState(attempt.id, id, false, null, accountId)
                        }
                        if (!started) return@withContext
                        val result = fitbitAuthRepository.logFood(linkedAttempt.toGoogleHealthFoodLogEntry().copy(expectedUserId = accountId))
                        val unknown = result.exceptionOrNull() as? HealthWriteUnconfirmed
                        if (result.isFailure) backupStateGate.withCommandGeneration(generation) {
                            mealLogger.updateGoogleHealthWriteState(attempt.id, id, unknown == null, unknown?.operationName)
                        }
                        result.getOrNull()?.let { logId ->
                            backupStateGate.withCommandGeneration(generation) {
                                mealLogger.applyConfirmedGoogleHealthUpload(attempt.id, logId, id)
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

    suspend fun updateMealOnGoogleHealthIfConnected(meal: LoggedMeal) {
        if (meal.googleHealthLogName != null) logMealToGoogleHealthIfConnected(meal)
    }

    private fun LoggedMeal.toGoogleHealthFoodLogEntry() = GoogleHealthFoodLogEntry(
        foodName = foodName,
        timestampMillis = timestamp,
        nutrients = nutrients.map { HealthNutrient(it.name, it.amount, it.unit) },
    )

    companion object {
        const val REVIEW_MESSAGE = "Check the existing meal in Google Health before syncing. Open sync details to review the previous upload."
        const val SYNC_NEEDS_ATTENTION = "Meal saved; Google Health sync needs attention"
        const val PENDING_MESSAGE = "Google Health sync didn't finish. Retry to sync the saved meal."
        const val FAILURE_MESSAGE = "Couldn't sync this meal with Google Health. Your change is saved on this device. Try again or reconnect Google Health in Settings."
    }
}
