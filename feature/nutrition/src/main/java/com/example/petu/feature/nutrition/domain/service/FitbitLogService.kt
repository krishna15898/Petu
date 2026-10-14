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

@Singleton
class FitbitLogService @Inject constructor(
    private val fitbitAuthRepository: FitbitAuthRepository,
    private val mealLogger: MealLogger,
    private val feedback: ActionFeedback,
    private val backupStateGate: BackupStateGate,
) {
    suspend fun logMealToFitbitIfConnected(meal: LoggedMeal) {
        if (fitbitAuthRepository.getAccessToken().isNullOrBlank()) {
            return
        }

        val admitted = backupStateGate.withStableState {
            val current = mealLogger.getMealById(meal.id)
            // New links and local photo corrections can be newer than this snapshot;
            // neither changes Fitbit's food payload. Still reject stale food/date edits.
            if (current == null || current.copy(
                    fitbitLogId = meal.fitbitLogId, imageFileName = meal.imageFileName,
                ) != meal) null
            else current to backupStateGate.captureCommandGeneration()
        } ?: return
        val (current, generation) = admitted
        if (current.fitbitLogId != null) {
            updateMealOnFitbitIfConnected(current)
        } else {
            currentCoroutineContext().ensureActive()
            // Once creation starts, deletion/caller cancellation must not discard a
            // returned remote ID. The configured Fitbit client bounds this request
            // at 60 seconds; local deletion never waits for this background section.
            withContext(NonCancellable) {
                val result = fitbitAuthRepository.logFood(current.toFitbitFoodLogEntry())
                if (result.isFailure && mealLogger.getMealById(meal.id) != null) reportFailure(result)
                result.getOrNull()?.let { logId ->
                    backupStateGate.withCommandGeneration(generation) {
                        mealLogger.attachFitbitLogOrQueueCleanup(meal.id, logId)
                    }
                }
            }
        }
    }

    suspend fun updateMealOnFitbitIfConnected(meal: LoggedMeal) {
        val token = fitbitAuthRepository.getAccessToken()
        val logId = meal.fitbitLogId

        if (token.isNullOrBlank() || logId == null) {
            return
        }

        reportFailure(fitbitAuthRepository.updateFoodLog(logId, meal.toFitbitFoodLogEntry()))
    }

    private fun reportFailure(result: Result<*>) {
        if (result.isFailure) feedback.show("Couldn't sync this meal with Fitbit. Your change is saved on this device. Try again or reconnect Fitbit in Settings.")
    }

    private fun LoggedMeal.toFitbitFoodLogEntry() = FitbitFoodLogEntry(
        foodName = foodName,
        timestampMillis = timestamp,
        nutrients = nutrients.associate { it.name to it.amount },
    )
}
