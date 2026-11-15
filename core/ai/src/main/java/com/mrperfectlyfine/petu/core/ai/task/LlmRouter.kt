package com.mrperfectlyfine.petu.core.ai.task

import com.mrperfectlyfine.petu.core.ai.catalog.ModelCatalog
import com.mrperfectlyfine.petu.core.ai.catalog.ModelInfo
import com.mrperfectlyfine.petu.core.ai.provider.ProviderId
import com.mrperfectlyfine.petu.core.ai.provider.local.ModelManager
import com.mrperfectlyfine.petu.core.ai.settings.AiSettings
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LlmRouter @Inject constructor(
    private val aiSettings: AiSettings,
    private val modelManager: ModelManager,
) {
    /**
     * Normal tasks use their mini-app selection, ignoring legacy per-task overrides.
     * Restricted tasks still enforce their declared routing policy. Whatever
     * comes back is tried exactly once by [LlmService]; there is no cross-provider
     * fallback if it fails - the model the user selected is the model that runs.
     */
    suspend fun resolve(task: LlmTask<*>): ModelInfo {
        // A restored/retired selection remains the user's choice until they replace
        // it explicitly. Validate before applying even a restricted task's policy.
        val modelId = task.miniApp?.let { aiSettings.modelIdFor(it).first() }
            ?: aiSettings.defaultModelId.first()
        val selected = ModelCatalog.find(modelId)
            ?: throw InvalidModelSelectionException()
        val override = aiSettings.taskOverride(task.id).first()?.let(ModelCatalog::find)
        return when (task.routing) {
            RoutingPolicy.LOCAL_ONLY ->
                override?.takeIf { it.provider == ProviderId.LOCAL }
                    ?: checkNotNull(localModel()) { "LOCAL_ONLY task has no local model in the catalog." }
            RoutingPolicy.DEFAULT -> selected
            RoutingPolicy.ONLINE_ONLY ->
                override?.takeIf { it.provider != ProviderId.LOCAL }
                    ?: checkNotNull(onlineDefault(selected)) { "ONLINE_ONLY task has no online model in the catalog." }
        }
    }

    // Now that the catalog holds several local models (Qwen3 0.6B, Qwen2.5 1.5B,
    // LFM2.5 1.2B, SmolLM3 3B), "the local model" has to mean "one the user has
    // actually downloaded" rather than just the first catalog entry - otherwise a
    // LOCAL_ONLY task could pick an undownloaded model and fail every time even
    // when a different local model is ready to use.
    private fun localModel(): ModelInfo? {
        val localModels = ModelCatalog.models.filter { it.provider == ProviderId.LOCAL }
        return localModels.firstOrNull { modelManager.isDownloaded(it.id) } ?: localModels.firstOrNull()
    }

    private fun onlineDefault(selected: ModelInfo): ModelInfo? =
        selected.takeIf { it.provider != ProviderId.LOCAL }
            ?: ModelCatalog.models.firstOrNull { it.provider != ProviderId.LOCAL }
}
