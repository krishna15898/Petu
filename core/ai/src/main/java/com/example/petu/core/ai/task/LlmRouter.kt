package com.example.petu.core.ai.task

import com.example.petu.core.ai.catalog.ModelCatalog
import com.example.petu.core.ai.catalog.ModelInfo
import com.example.petu.core.ai.provider.ProviderId
import com.example.petu.core.ai.settings.AiSettings
import com.example.petu.core.common.AppError
import com.example.petu.core.common.AppResult
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LlmRouter @Inject constructor(
    private val aiSettings: AiSettings,
) {
    /** Resolves a task to the (provider, model) it should run against, applying overrides and the privacy gate. */
    suspend fun resolve(task: LlmTask<*>): AppResult<ModelInfo> {
        val overrideId = aiSettings.taskOverride(task.id).first()
        val candidate = overrideId?.let { ModelCatalog.find(it) }
            ?: when (task.routing) {
                RoutingPolicy.LOCAL_ONLY, RoutingPolicy.LOCAL_FIRST -> localModel() ?: onlineDefault()
                RoutingPolicy.DEFAULT -> plainDefault()
                RoutingPolicy.ONLINE_ONLY -> onlineDefault()
            }
            ?: ModelCatalog.default

        if (!task.sensitiveData || candidate.provider == ProviderId.LOCAL) {
            return AppResult.Success(candidate)
        }

        val onlineAllowed = aiSettings.financeOnlineLlmAllowed.first()
        if (onlineAllowed) return AppResult.Success(candidate)

        return when (task.routing) {
            RoutingPolicy.ONLINE_ONLY -> AppResult.Failure(AppError.Llm.BlockedByPrivacyPolicy)
            else -> localModel()?.let { AppResult.Success(it) }
                ?: AppResult.Failure(AppError.Llm.LocalModelUnavailable)
        }
    }

    /**
     * Online model to retry with when a LOCAL_FIRST task's local attempt fails - never
     * LOCAL. Still respects the privacy gate: a sensitive task can't escape onto an
     * online provider just because local failed, unless the privacy toggle allows it -
     * mirrors the same check [resolve] applies to its own candidate.
     */
    suspend fun onlineFallback(task: LlmTask<*>): ModelInfo? {
        val candidate = onlineDefault() ?: return null
        if (!task.sensitiveData) return candidate
        return candidate.takeIf { aiSettings.financeOnlineLlmAllowed.first() }
    }

    private fun localModel(): ModelInfo? = ModelCatalog.models.firstOrNull { it.provider == ProviderId.LOCAL }

    /** The user's plain global default, whatever provider it is - unrestricted, unlike [onlineDefault]. */
    private suspend fun plainDefault(): ModelInfo? = ModelCatalog.find(aiSettings.defaultModelId.first())

    private suspend fun onlineDefault(): ModelInfo? =
        plainDefault()?.takeIf { it.provider != ProviderId.LOCAL }
            ?: ModelCatalog.models.firstOrNull { it.provider != ProviderId.LOCAL }
}
