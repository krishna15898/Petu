package com.example.petu.feature.nutrition.domain.ai

import android.content.Context
import android.content.pm.ServiceInfo
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.example.petu.core.ai.provider.LlmPart
import com.example.petu.core.ai.task.LlmService
import com.example.petu.core.common.AppResult
import com.example.petu.core.common.toUserMessage
import com.example.petu.feature.nutrition.data.model.MealAnalysisStatus
import com.example.petu.feature.nutrition.domain.repository.MealLogger
import com.example.petu.feature.nutrition.domain.service.FitbitLogService
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.CancellationException

@HiltWorker
class NutritionMealAnalysisWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val mealLogger: MealLogger,
    private val llmService: LlmService,
    private val fitbitLogService: FitbitLogService,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val mealId = inputData.getLong(KEY_MEAL_ID, -1L)
        if (mealId <= 0L) return Result.failure()

        val meal = mealLogger.getMealById(mealId) ?: return Result.success()
        if (meal.analysisStatus == MealAnalysisStatus.COMPLETE) return Result.success()

        val input = meal.analysisInputText?.trim().orEmpty()
        val modelId = meal.analysisModelId?.trim().orEmpty()
        if (input.isBlank() || modelId.isBlank()) {
            return fail(meal, "The pending meal is missing its analysis input.")
        }

        NutritionAiNotifications.ensureChannel(applicationContext)
        setForeground(
            ForegroundInfo(
                NutritionAiNotifications.foregroundNotificationId(mealId),
                NutritionAiNotifications.foreground(applicationContext, meal),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            ),
        )

        return try {
            when (
                val result = llmService.executeWithModel(
                    task = NutritionTasks.analyzeText,
                    modelId = modelId,
                    system = NutritionPrompts.analyzeTextSystem(),
                    parts = listOf(LlmPart.Text(input)),
                )
            ) {
                is AppResult.Success -> {
                    val normalized = NutritionResultNormalizer.normalize(result.value)
                    val completed = meal.copy(
                        foodName = normalized.foodName,
                        nutrients = normalized.nutrients,
                        analysisStatus = MealAnalysisStatus.COMPLETE,
                        analysisInputText = null,
                        analysisModelId = null,
                        analysisError = null,
                    )
                    mealLogger.updateMeal(completed)
                    fitbitLogService.logMealToFitbitIfConnected(completed)
                    NutritionAiNotifications.showCompleted(applicationContext, completed)
                    Result.success()
                }
                is AppResult.Failure -> fail(meal, result.error.toUserMessage())
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            fail(meal, error.message ?: "Local meal analysis failed.")
        }
    }

    private suspend fun fail(meal: com.example.petu.feature.nutrition.data.model.LoggedMeal, message: String): Result {
        val failed = meal.copy(
            analysisStatus = MealAnalysisStatus.FAILED,
            analysisError = message.take(MAX_ERROR_CHARS),
        )
        mealLogger.updateMeal(failed)
        NutritionAiNotifications.showFailed(applicationContext, failed)
        return Result.success()
    }

    companion object {
        const val KEY_MEAL_ID = "meal_id"
        private const val MAX_ERROR_CHARS = 240
    }
}
