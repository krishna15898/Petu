package com.example.petu.core.ai.task

import com.example.petu.core.ai.catalog.ModelCatalog
import com.example.petu.core.ai.catalog.ModelInfo
import com.example.petu.core.ai.provider.ProviderId
import com.example.petu.core.ai.settings.AiSettings
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LlmRouter @Inject constructor(
    private val aiSettings: AiSettings,
) {
    /**
     * Resolves a task to the (provider, model) it should run against - a per-task
     * override if one is set, otherwise whatever the routing policy picks. Whatever
     * comes back is tried exactly once by [LlmService]; there is no cross-provider
     * fallback if it fails - the model the user selected is the model that runs.
     */
    suspend fun resolve(task: LlmTask<*>): ModelInfo {
        val overrideId = aiSettings.taskOverride(task.id).first()
        return overrideId?.let { ModelCatalog.find(it) }
            ?: when (task.routing) {
                RoutingPolicy.LOCAL_ONLY -> localModel() ?: onlineDefault()
                RoutingPolicy.DEFAULT -> plainDefault()
                RoutingPolicy.ONLINE_ONLY -> onlineDefault()
            }
            ?: ModelCatalog.default
    }

    private fun localModel(): ModelInfo? = ModelCatalog.models.firstOrNull { it.provider == ProviderId.LOCAL }

    /** The user's plain global default, whatever provider it is - unrestricted, unlike [onlineDefault]. */
    private suspend fun plainDefault(): ModelInfo? = ModelCatalog.find(aiSettings.defaultModelId.first())

    private suspend fun onlineDefault(): ModelInfo? =
        plainDefault()?.takeIf { it.provider != ProviderId.LOCAL }
            ?: ModelCatalog.models.firstOrNull { it.provider != ProviderId.LOCAL }
}
