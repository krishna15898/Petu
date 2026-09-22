package com.example.petu.core.ai.task

import com.example.petu.core.ai.catalog.ModelCatalog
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
        val model = router.resolve(task)
        val capabilities = buildSet {
            addAll(task.requiredCapabilities)
            if (parts.any { it is LlmPart.Image }) add(LlmCapability.VISION)
        }
        if (LlmCapability.VISION in capabilities && !model.supportsVision) {
            return AppResult.Failure(
                AppError.Llm.UnsupportedCapability(
                    capability = "image input",
                    modelName = model.displayName,
                ),
            )
        }
        return callProvider(model, task, system, parts)
    }

    /**
     * Executes against the exact model captured when durable background work was
     * queued. This prevents a user changing the global model while a job is pending
     * from silently moving that already-queued input to another provider.
     */
    suspend fun <T> executeWithModelId(
        modelId: String,
        task: LlmTask<T>,
        system: String? = null,
        parts: List<LlmPart>,
    ): AppResult<T> {
        val model = ModelCatalog.find(modelId)
            ?: return AppResult.Failure(
                AppError.Unexpected(IllegalArgumentException("Unknown model id: $modelId")),
            )
        val routingMismatch =
            (task.routing == RoutingPolicy.LOCAL_ONLY && model.provider != ProviderId.LOCAL) ||
                (task.routing == RoutingPolicy.ONLINE_ONLY && model.provider == ProviderId.LOCAL)
        if (routingMismatch) {
            return AppResult.Failure(
                AppError.Unexpected(
                    IllegalStateException(
                        "Pinned model ${model.id} violates ${task.routing} for task ${task.id}",
                    ),
                ),
            )
        }
        val capabilities = buildSet {
            addAll(task.requiredCapabilities)
            if (parts.any { it is LlmPart.Image }) add(LlmCapability.VISION)
        }
        if (LlmCapability.VISION in capabilities && !model.supportsVision) {
            return AppResult.Failure(
                AppError.Llm.UnsupportedCapability(
                    capability = "image input",
                    modelName = model.displayName,
                ),
            )
        }
        return callProvider(model, task, system, parts)
    }

    private suspend fun <T> callProvider(
        model: ModelInfo,
        task: LlmTask<T>,
        system: String?,
        parts: List<LlmPart>,
    ): AppResult<T> {
        val provider = providers[model.provider]
            ?: return AppResult.Failure(
                AppError.Unexpected(IllegalStateException("No LlmProvider registered for ${model.provider}")),
            )

        val request = LlmRequest(model = model, system = system, parts = parts, jsonSchema = task.jsonSchema)
        val response = provider.generate(request)
        if (response is AppResult.Failure) return response

        val raw = (response as AppResult.Success).value.text
        val decoded = decode(task, raw)
        if (
            decoded is AppResult.Failure &&
            decoded.error is AppError.Llm.UnparseableOutput &&
            model.provider == ProviderId.LOCAL &&
            task.jsonSchema != null
        ) {
            return repairLocalJson(provider, model, task, raw)
        }
        return decoded
    }

    /**
     * Local LiteRT-LM has no grammar-constrained structured output. One bounded
     * repair turn is cheaper and much more useful than immediately surfacing a
     * parse error, while still honoring the exact same selected local model.
     */
    private suspend fun <T> repairLocalJson(
        provider: LlmProvider,
        model: ModelInfo,
        task: LlmTask<T>,
        invalid: String,
    ): AppResult<T> {
        val repair = LlmRequest(
            model = model,
            system = "Return valid JSON only. Do not add markdown or explanation.",
            parts = listOf(
                LlmPart.Text(
                    "Repair this response so it matches the schema exactly.\n" +
                        "Schema: ${task.jsonSchema}\n" +
                        "Invalid response: ${invalid.take(MAX_REPAIR_CHARS)}",
                ),
            ),
            jsonSchema = task.jsonSchema,
        )
        return when (val retried = provider.generate(repair)) {
            is AppResult.Failure -> retried
            is AppResult.Success -> decode(task, retried.value.text)
        }
    }

    private fun <T> decode(task: LlmTask<T>, rawText: String): AppResult<T> {
        val cleaned = rawText.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        return try {
            AppResult.Success(json.decodeFromString(task.serializer, cleaned))
        } catch (_: Exception) {
            AppResult.Failure(AppError.Llm.UnparseableOutput(raw = rawText))
        }
    }

    private companion object {
        const val MAX_REPAIR_CHARS = 16_000
    }
}
