package com.mrperfectlyfine.petu.core.ai.task

import com.mrperfectlyfine.petu.core.ai.provider.ProviderId
import com.mrperfectlyfine.petu.core.ai.provider.local.ModelManager
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Checks selected-model readiness for durable background work.
 *
 * Local work requires downloaded weights; online selections can be queued directly.
 * An unavailable local model is not queued into work that can never run.
 */
@Singleton
class LocalAiExecutionPolicy @Inject constructor(
    private val router: LlmRouter,
    private val modelManager: ModelManager,
) {
    /** Online requests also use durable work; local requests require installed weights. */
    suspend fun readyModelId(task: LlmTask<*>): String? {
        val model = router.resolve(task)
        return model.id.takeIf {
            model.provider != ProviderId.LOCAL || modelManager.isDownloaded(model.id)
        }
    }

    suspend fun readyLocalModelId(task: LlmTask<*>): String? {
        val model = router.resolve(task)
        return model.id.takeIf {
            model.provider == ProviderId.LOCAL && modelManager.isDownloaded(model.id)
        }
    }
}
