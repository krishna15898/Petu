package com.mrperfectlyfine.petu.core.ai.task

import com.mrperfectlyfine.petu.core.ai.catalog.ModelCatalog
import com.mrperfectlyfine.petu.core.ai.provider.ProviderId
import com.mrperfectlyfine.petu.core.ai.provider.local.ModelManager
import com.mrperfectlyfine.petu.core.ai.settings.AiSettings
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.serializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

/**
 * Table tests for [LlmRouter.resolve]'s routing logic. [AiSettings] is DataStore-backed
 * (real Android Context underneath), so it's mocked here rather than constructed for
 * real - the router's own decision table is what's under test, not DataStore itself.
 */
class LlmRouterTest {

    private val onlineDefaultId = "gemini-3.8-flash" // ModelCatalog.default
    private val localModelId = "local-qwen2.5-1.5b" // a ProviderId.LOCAL entry in ModelCatalog

    private fun router(
        defaultModelId: String = onlineDefaultId,
        override: String? = null,
        downloadedLocalModelId: String? = null,
    ): LlmRouter {
        val settings = mock<AiSettings>()
        whenever(settings.defaultModelId).thenReturn(flowOf(defaultModelId))
        whenever(settings.taskOverride(any())).thenReturn(flowOf(override))
        // isDownloaded() defaulting to false (mockito's default for an unstubbed
        // Boolean-returning call) is fine for every test that doesn't care - it just
        // falls through to "first local catalog entry", same as before this check
        // existed.
        val modelManager = mock<ModelManager>()
        if (downloadedLocalModelId != null) {
            whenever(modelManager.isDownloaded(downloadedLocalModelId)).thenReturn(true)
        }
        return LlmRouter(settings, modelManager)
    }

    private fun task(routing: RoutingPolicy = RoutingPolicy.DEFAULT) =
        LlmTask(id = "test-task", routing = routing, serializer = String.serializer())

    @Test
    fun `unknown saved selection blocks every routing policy even with a valid legacy override`() = runBlocking {
        RoutingPolicy.entries.forEach { policy ->
            val error = runCatching {
                router(defaultModelId = "retired-provider-model", override = onlineDefaultId)
                    .resolve(task(policy))
            }.exceptionOrNull()
            assertTrue("$policy must require an explicit replacement selection", error is InvalidModelSelectionException)
        }
    }

    @Test
    fun `restored ChatGPT selection keeps account routing for new remotely discovered models`() = runBlocking {
        val id = "chatgpt/future-account-model"
        val result = router(defaultModelId = id, override = onlineDefaultId).resolve(task())
        assertEquals(id, result.id)
        assertEquals(ProviderId.CHATGPT, result.provider)
    }

    @Test
    fun `a DEFAULT task resolves to the user's plain global default`() = runBlocking {
        val result = router().resolve(task())

        assertEquals(ModelCatalog.find(onlineDefaultId), result)
    }

    @Test
    fun `a DEFAULT task honors a LOCAL global default instead of silently substituting an online model`() = runBlocking {
        // Regression test: onlineDefault()'s LOCAL-provider filter used to be applied to
        // DEFAULT-routed tasks too, so picking the local model as the global default had
        // no effect - every DEFAULT task silently ran against Gemini instead.
        val result = router(defaultModelId = localModelId).resolve(task())

        assertEquals(ModelCatalog.find(localModelId), result)
    }

    @Test
    fun `legacy per-task model cannot override the selected global model`() = runBlocking {
        val result = router(defaultModelId = onlineDefaultId, override = localModelId).resolve(task())
        assertEquals(onlineDefaultId, result.id)
    }

    @Test
    fun `a LOCAL_ONLY task resolves to a local model regardless of the global default`() = runBlocking {
        val result = router(defaultModelId = onlineDefaultId).resolve(task(routing = RoutingPolicy.LOCAL_ONLY))

        assertEquals(ProviderId.LOCAL, result.provider)
    }

    @Test
    fun `LOCAL_ONLY prefers a downloaded local model over the first catalog entry`() = runBlocking {
        // The catalog holds several local models now - "the local model" has to mean
        // one the user actually has, not just whichever is listed first.
        val downloadedId = "local-smollm3-3b"
        val result = router(downloadedLocalModelId = downloadedId).resolve(task(routing = RoutingPolicy.LOCAL_ONLY))

        assertEquals(ModelCatalog.find(downloadedId), result)
    }

    @Test
    fun `an ONLINE_ONLY task never resolves to the local model, even when it's the global default`() = runBlocking {
        val result = router(defaultModelId = localModelId).resolve(task(routing = RoutingPolicy.ONLINE_ONLY))

        assertEquals(onlineDefaultId, result.id)
    }

    @Test
    fun `ONLINE_ONLY ignores a local per-task override`() = runBlocking {
        val result = router(override = localModelId).resolve(task(routing = RoutingPolicy.ONLINE_ONLY))

        assertEquals(ProviderId.GEMINI, result.provider)
    }

    @Test
    fun `LOCAL_ONLY ignores an online per-task override`() = runBlocking {
        val result = router(override = onlineDefaultId).resolve(task(routing = RoutingPolicy.LOCAL_ONLY))

        assertEquals(ProviderId.LOCAL, result.provider)
    }
}
