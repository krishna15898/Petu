package com.example.petu.core.ai.task

import com.example.petu.core.ai.catalog.ModelCatalog
import com.example.petu.core.ai.provider.ProviderId
import com.example.petu.core.ai.settings.AiSettings
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.serializer
import org.junit.Assert.assertEquals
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

    private val onlineDefaultId = "gemini-2.5-flash" // ModelCatalog.default
    private val localModelId = "local-qwen2.5-1.5b" // the ProviderId.LOCAL entry in ModelCatalog

    private fun router(
        defaultModelId: String = onlineDefaultId,
        override: String? = null,
    ): LlmRouter {
        val settings = mock<AiSettings>()
        whenever(settings.defaultModelId).thenReturn(flowOf(defaultModelId))
        whenever(settings.taskOverride(any())).thenReturn(flowOf(override))
        return LlmRouter(settings)
    }

    private fun task(routing: RoutingPolicy = RoutingPolicy.DEFAULT) =
        LlmTask(id = "test-task", routing = routing, serializer = String.serializer())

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
    fun `a LOCAL_ONLY task resolves to a local model regardless of the global default`() = runBlocking {
        val result = router(defaultModelId = onlineDefaultId).resolve(task(routing = RoutingPolicy.LOCAL_ONLY))

        assertEquals(ProviderId.LOCAL, result.provider)
    }

    @Test
    fun `an ONLINE_ONLY task never resolves to the local model, even when it's the global default`() = runBlocking {
        val result = router(defaultModelId = localModelId).resolve(task(routing = RoutingPolicy.ONLINE_ONLY))

        assertEquals(onlineDefaultId, result.id)
    }

    @Test
    fun `a per-task override takes precedence over the routing policy`() = runBlocking {
        val result = router(override = localModelId).resolve(task(routing = RoutingPolicy.ONLINE_ONLY))

        assertEquals(ModelCatalog.find(localModelId), result)
    }
}
