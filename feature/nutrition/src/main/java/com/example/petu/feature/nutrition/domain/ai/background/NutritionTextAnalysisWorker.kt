package com.example.petu.feature.nutrition.domain.ai.background

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.petu.core.ai.provider.LlmPart
import com.example.petu.core.ai.task.LlmService
import com.example.petu.core.common.AppResult
import com.example.petu.core.common.toUserMessage
import com.example.petu.feature.nutrition.data.model.LoggedMeal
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
    private val store: PendingMealAnalysisStore,
    private val llmService: LlmService,
    private val mealLogger: MealLogger,
    private val fitbitLogService: FitbitLogService,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val jobId = inputData.getString(KEY_JOB_ID) ?: return Result.failure()
        val job = store.get(jobId) ?: return Result.success()

        mealLogger.getMealByAnalysisJobId(jobId)?.let { existing ->
            store.remove(jobId)
            NutritionAiNotifications.notifyCompleted(applicationContext, existing, jobId)
            return Result.success()
        }

        setForeground(NutritionAiNotifications.foregroundInfo(applicationContext, job))
        store.markProcessing(jobId)

        return try {
            when (
                val result = llmService.executeWithModelId(
                    task = NutritionTasks.analyzeText,
                    modelId = job.modelId,
                    system = NutritionPrompts.analyzeTextSystem(),
                    parts = listOf(LlmPart.Text(job.description)),
                )
            ) {
                is AppResult.Success -> {
                    val normalized = NutritionResultNormalizer.normalize(result.value)
                    val mealId = mealLogger.logMeal(
                        LoggedMeal(
                            foodName = normalized.foodName,
                            imageFileName = null,
                            timestamp = job.timestamp,
                            nutrients = normalized.nutrients,
                            analysisJobId = job.id,
                        ),
                    )
                    val meal = checkNotNull(mealLogger.getMealById(mealId))
                    runCatching { fitbitLogService.logMealToFitbitIfConnected(meal) }
                    store.remove(jobId)
                    NutritionAiNotifications.notifyCompleted(applicationContext, meal, jobId)
                    Result.success()
                }
                is AppResult.Failure -> {
                    store.markFailed(jobId, result.error.toUserMessage())
                    NutritionAiNotifications.cancelProcessing(applicationContext, jobId)
                    Result.success()
                }
            }
        } catch (cancelled: CancellationException) {
            store.markPending(jobId)
            throw cancelled
        } catch (error: Exception) {
            store.markFailed(jobId, error.message ?: "Meal analysis failed")
            NutritionAiNotifications.cancelProcessing(applicationContext, jobId)
            Result.success()
        }
    }

    companion object {
        const val KEY_JOB_ID = "job_id"
    }
}
