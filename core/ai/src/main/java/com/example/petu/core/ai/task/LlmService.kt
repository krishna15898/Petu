package com.example.petu.core.ai.task

import com.example.petu.core.ai.catalog.ModelInfo
import com.example.petu.core.ai.provider.LlmPart
import com.example.petu.core.ai.provider.LlmProvider
import com.example.petu.core.ai.provider.LlmRequest
import com.example.petu.core.ai.provider.ProviderId
import com.example.petu.core.common.AppError
import com.example.petu.core.common.AppResult
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LlmService @Inject constructor(
    private val router: LlmRouter,
    private val providers: Map<ProviderId, @JvmSuppressWildcards LlmProvider>,
) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun <T> execute(
        task: LlmTask<T>,
        system: String? = null,
        parts: List<LlmPart>,
    ): AppResult<T> {
        val model = when (val resolved = router.resolve(task)) {
            is AppResult.Failure -> return resolved
            is AppResult.Success -> resolved.value
        }

        val result = callProvider(model, task, system, parts)
        val fallbackEligible = task.routing == RoutingPolicy.LOCAL_FIRST &&
            model.provider == ProviderId.LOCAL &&
            result is AppResult.Failure &&
            result.error == AppError.Llm.LocalModelUnavailable
        if (!fallbackEligible) return result

        val onlineModel = router.onlineFallback(task) ?: return result
        return callProvider(onlineModel, task, system, parts)
    }

    private suspend fun <T> callProvider(
        model: ModelInfo,
        task: LlmTask<T>,
        system: String?,
        parts: List<LlmPart>,
    ): AppResult<T> {
        val provider = providers[model.provider]
            ?: return AppResult.Failure(AppError.Unexpected(IllegalStateException("No LlmProvider registered for ${model.provider}")))

        val request = LlmRequest(model = model, system = system, parts = parts, jsonSchema = task.jsonSchema)
        return when (val response = provider.generate(request)) {
            is AppResult.Failure -> response
            is AppResult.Success -> decode(task, response.value.text)
        }
    }

    private fun <T> decode(task: LlmTask<T>, rawText: String): AppResult<T> {
        val cleaned = rawText.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        return try {
            AppResult.Success(json.decodeFromString(task.serializer, cleaned))
        } catch (e: Exception) {
            AppResult.Failure(AppError.Llm.UnparseableOutput(raw = rawText))
        }
    }
}
