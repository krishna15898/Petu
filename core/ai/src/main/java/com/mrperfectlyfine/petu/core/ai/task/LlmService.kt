package com.mrperfectlyfine.petu.core.ai.task

import com.mrperfectlyfine.petu.core.ai.catalog.ModelCatalog
import com.mrperfectlyfine.petu.core.ai.catalog.ModelInfo
import com.mrperfectlyfine.petu.core.ai.prompt.AiPromptStore
import com.mrperfectlyfine.petu.core.ai.provider.LlmPart
import com.mrperfectlyfine.petu.core.ai.provider.LlmProvider
import com.mrperfectlyfine.petu.core.ai.provider.LlmRequest
import com.mrperfectlyfine.petu.core.ai.provider.ProviderId
import com.mrperfectlyfine.petu.core.ai.provider.local.localExecutionFailure
import com.mrperfectlyfine.petu.core.common.AppError
import com.mrperfectlyfine.petu.core.common.AppResult
import com.mrperfectlyfine.petu.core.common.LocalExecutionStage
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton

@Singleton
class LlmService @Inject constructor(
    private val router: LlmRouter,
    private val providers: Map<ProviderId, @JvmSuppressWildcards Provider<LlmProvider>>,
    private val timings: com.mrperfectlyfine.petu.core.ai.timing.ModelRunTimings,
    private val promptStore: AiPromptStore,
) {
    private val json by lazy { Json { ignoreUnknownKeys = true } }

    suspend fun <T> execute(
        task: LlmTask<T>,
        system: String? = null,
        parts: List<LlmPart>,
    ): AppResult<T> {
        val model = try {
            router.resolve(task)
        } catch (_: InvalidModelSelectionException) {
            return AppResult.Failure(AppError.Llm.InvalidModelSelection)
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

    /**
     * Executes against the exact model captured when durable background work was
     * queued. This prevents a user changing a mini-app model while a job is pending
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
                AppError.Llm.InvalidModelSelection,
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
        // Routing/capability failures are not model runs. Measure the full request,
        // including lazy initialization, provider queueing/loading and typed decoding.
        if (model.provider !in providers) return callProviderOnce(model, task, system, parts)
        val start = System.nanoTime()
        val result = callProviderOnce(model, task, system, parts)
        val elapsed = ((System.nanoTime() - start) / 1_000_000).coerceAtLeast(0)
        try {
            timings.record(model.id, task.id, elapsed, result is AppResult.Success)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            com.mrperfectlyfine.petu.core.common.PetuDiagnostics.failure("ai.timing", "cache_write_failed", error)
        }
        return result
    }

    private suspend fun <T> callProviderOnce(
        model: ModelInfo,
        task: LlmTask<T>,
        system: String?,
        parts: List<LlmPart>,
    ): AppResult<T> {
        val providerFactory = providers[model.provider]
            ?: return AppResult.Failure(
                AppError.Unexpected(IllegalStateException("No LlmProvider registered for ${model.provider}")),
            )

        val instructions = try {
            task.prompt?.let { prompt ->
                val editable = promptStore.get(task.id)?.instructions ?: prompt.instructions
                listOfNotNull(editable, system, prompt.outputRules).joinToString("\n\n")
            } ?: system
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            return AppResult.Failure(AppError.Unexpected(error))
        }
        val request = LlmRequest(model = model, system = instructions, parts = parts, jsonSchema = task.jsonSchema,
            maxOutputTokens = task.maxOutputTokens)
        // Resolving a task must not initialize unrelated providers or their secure stores.
        val provider = try {
            providerFactory.get()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            return providerFailure(model, LocalExecutionStage.PROVIDER, error)
        } catch (error: LinkageError) {
            return providerFailure(model, LocalExecutionStage.PROVIDER, error)
        }
        val response = try {
            // The native runtime can fail while loading its classes or while
            // generating. Keep both boundaries inside the same one-attempt guard.
            provider.generate(request)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            return providerFailure(model, LocalExecutionStage.GENERATION, error)
        } catch (error: LinkageError) {
            // Missing native symbols / incompatible runtime methods are recoverable
            // task failures. VM failures and native process signals are not.
            return providerFailure(model, LocalExecutionStage.GENERATION, error)
        }
        if (response is AppResult.Failure) return response

        val raw = (response as AppResult.Success).value.text
        return decode(task, raw)
    }

    private fun providerFailure(model: ModelInfo, stage: LocalExecutionStage, error: Throwable) =
        AppResult.Failure(
            if (model.provider == ProviderId.LOCAL) localExecutionFailure(model.displayName, stage, error)
            else AppError.Unexpected(error),
        )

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

}
