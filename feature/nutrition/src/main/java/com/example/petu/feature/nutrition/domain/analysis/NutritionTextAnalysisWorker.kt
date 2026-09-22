package com.example.petu.feature.nutrition.domain.analysis

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.petu.core.ai.provider.LlmPart
import com.example.petu.core.ai.task.LlmService
import com.example.petu.core.common.AppResult
import com.example.petu.core.common.toUserMessage
import com.example.petu.feature.nutrition.data.model.MealAnalysisStatus
import com.example.petu.feature.nutrition.domain.ai.NutritionPrompts
import com.example.petu.feature.nutrition.domain.ai.NutritionResultNormalizer
import com.example.petu.feature.nutrition.domain.ai.NutritionTasks
import com.example.petu.feature.nutrition.domain.repository.MealLogger
import com.example.petu.feature.nutrition.domain.service.FitbitLogService
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException

@HiltWorker
class NutritionTextAnalysisWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val mealLogger: MealLogger,
    private val llmService: LlmService,
    private val fitbitLogService: FitbitLogService,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val mealId = inputData.getLong(KEY_MEAL_ID, 0L)
        if (mealId <= 0L) return Result.failure()

        val meal = mealLogger.getMealById(mealId) ?: return Result.success()
        if (meal.analysisStatus != MealAnalysisStatus.PENDING) return Result.success()

        val description = meal.analysisInputText?.trim().orEmpty()
        if (description.isBlank()) {
            mealLogger.updateMeal(
                meal.copy(
                    analysisStatus = MealAnalysisStatus.FAILED,
                    analysisError = "The meal description is missing.",
                ),
            )
            return Result.failure()
        }

        return try {
            when (
                val result = llmService.execute(
                    task = NutritionTasks.analyzeText,
                    system = NutritionPrompts.analyzeTextSystem(),
                    parts = listOf(LlmPart.Text(description)),
                )
            ) {
                is AppResult.Success -> {
                    val normalized = NutritionResultNormalizer.normalize(result.value)
                    val completed = meal.copy(
                        foodName = normalized.foodName,
                        nutrients = normalized.nutrients,
                        analysisStatus = MealAnalysisStatus.COMPLETE,
                        analysisInputText = null,
                        analysisError = null,
                    )
                    mealLogger.updateMeal(completed)
                    fitbitLogService.logMealToFitbitIfConnected(completed)
                    NutritionAnalysisNotifications.showCompleted(applicationContext, completed)
                    Result.success()
                }

                is AppResult.Failure -> {
                    mealLogger.updateMeal(
                        meal.copy(
                            analysisStatus = MealAnalysisStatus.FAILED,
                            analysisError = result.error.toUserMessage(),
                        ),
                    )
                    Result.failure()
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            if (runAttemptCount < MAX_RETRIES) {
                Result.retry()
            } else {
                mealLogger.updateMeal(
                    meal.copy(
                        analysisStatus = MealAnalysisStatus.FAILED,
                        analysisError = error.message ?: "Background analysis failed.",
                    ),
                )
                Result.failure()
            }
        }
    }

    companion object {
        const val KEY_MEAL_ID = "meal_id"
        private const val MAX_RETRIES = 2
    }
}
