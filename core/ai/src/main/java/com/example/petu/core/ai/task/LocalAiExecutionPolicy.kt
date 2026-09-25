package com.example.petu.core.ai.task

import com.example.petu.core.ai.provider.ProviderId
import com.example.petu.core.ai.provider.local.ModelManager
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Answers whether a task should be handed off to durable local background work.
 *
 * Only an actually-downloaded local model qualifies. An undownloaded local catalog
 * entry is left to the normal synchronous path so callers can surface the existing
 * model-unavailable behavior instead of creating a job that can never run.
 */
@Singleton
class LocalAiExecutionPolicy @Inject constructor(
    private val router: LlmRouter,
    private val modelManager: ModelManager,
) {
    suspend fun readyLocalModelId(task: LlmTask<*>): String? {
        val model = router.resolve(task)
        return model.id.takeIf {
            model.provider == ProviderId.LOCAL && modelManager.isDownloaded(model.id)
        }
    }
}
