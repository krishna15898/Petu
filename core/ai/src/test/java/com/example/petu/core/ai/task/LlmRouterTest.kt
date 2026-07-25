package com.example.petu.core.ai.task

import com.example.petu.core.ai.catalog.ModelCatalog
import com.example.petu.core.ai.provider.ProviderId
import com.example.petu.core.ai.settings.AiSettings
import com.example.petu.core.common.AppError
import com.example.petu.core.common.AppResult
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
 * Table tests for [LlmRouter.resolve]'s routing + privacy-gate logic (see
 * 05-roadmap.md's verification strategy: "router/privacy-gate table tests").
 * [AiSettings] is DataStore-backed (real Android Context underneath), so it's
 * mocked here rather than constructed for real - the router's own decision table
 * is what's under test, not DataStore itself.
 */
class LlmRouterTest {

    private val onlineDefaultId = "gemini-2.5-flash" // ModelCatalog.default
    private val localModelId = "local-qwen2.5-1.5b" // the ProviderId.LOCAL entry in ModelCatalog

    private fun router(
        defaultModelId: String = onlineDefaultId,
        financeOnlineLlmAllowed: Boolean = false,
        override: String? = null,
    ): LlmRouter {
        val settings = mock<AiSettings>()
        whenever(settings.defaultModelId).thenReturn(flowOf(defaultModelId))
        whenever(settings.financeOnlineLlmAllowed).thenReturn(flowOf(financeOnlineLlmAllowed))
        whenever(settings.taskOverride(any())).thenReturn(flowOf(override))
        return LlmRouter(settings)
    }

    private fun task(
        routing: RoutingPolicy = RoutingPolicy.DEFAULT,
        sensitiveData: Boolean = false,
    ) = LlmTask(id = "test-task", routing = routing, sensitiveData = sensitiveData, serializer = String.serializer())

    @Test
    fun `non-sensitive DEFAULT task resolves to the online default regardless of the privacy setting`() = runBlocking {
        val result = router(financeOnlineLlmAllowed = false).resolve(task(sensitiveData = false))

        assertEquals(AppResult.Success(ModelCatalog.find(onlineDefaultId)), result)
    }

    @Test
    fun `non-sensitive DEFAULT task honors a LOCAL global default instead of silently substituting an online model`() = runBlocking {
        // Regression test: onlineDefault()'s LOCAL-provider filter used to be applied to
        // DEFAULT-routed tasks too, so picking the local model as the global default had
        // no effect - every DEFAULT task silently ran against Gemini instead.
        val result = router(defaultModelId = localModelId).resolve(task(sensitiveData = false))

        assertEquals(AppResult.Success(ModelCatalog.find(localModelId)), result)
    }

    @Test
    fun `sensitive DEFAULT task resolves online when the privacy setting allows it`() = runBlocking {
        val result = router(financeOnlineLlmAllowed = true).resolve(task(sensitiveData = true))

        assertEquals(AppResult.Success(ModelCatalog.find(onlineDefaultId)), result)
    }

    @Test
    fun `sensitive DEFAULT task falls back to local when the privacy setting disallows online`() = runBlocking {
        val result = router(financeOnlineLlmAllowed = false).resolve(task(routing = RoutingPolicy.DEFAULT, sensitiveData = true))

        assertTrue(result is AppResult.Success)
        assertEquals(ProviderId.LOCAL, (result as AppResult.Success).value.provider)
    }

    @Test
    fun `sensitive ONLINE_ONLY task is blocked, not silently downgraded to local, when privacy disallows online`() = runBlocking {
        val result = router(financeOnlineLlmAllowed = false).resolve(task(routing = RoutingPolicy.ONLINE_ONLY, sensitiveData = true))

        assertEquals(AppResult.Failure(AppError.Llm.BlockedByPrivacyPolicy), result)
    }

    @Test
    fun `LOCAL_ONLY task resolves to a local model and bypasses the privacy gate entirely`() = runBlocking {
        // Privacy setting is off (would normally block sensitive online use), but since
        // the routing policy already picked a LOCAL provider, the gate never applies.
        val result = router(financeOnlineLlmAllowed = false).resolve(task(routing = RoutingPolicy.LOCAL_ONLY, sensitiveData = true))

        assertTrue(result is AppResult.Success)
        assertEquals(ProviderId.LOCAL, (result as AppResult.Success).value.provider)
    }

    @Test
    fun `a per-task override takes precedence over the routing policy`() = runBlocking {
        val result = router(override = localModelId).resolve(task(routing = RoutingPolicy.ONLINE_ONLY, sensitiveData = false))

        assertEquals(AppResult.Success(ModelCatalog.find(localModelId)), result)
    }

    @Test
    fun `an override for a sensitive task still passes through the privacy gate`() = runBlocking {
        // The override resolves to an online model, but the task is sensitive and
        // online use is disallowed - the gate still applies to overridden candidates.
        val result = router(financeOnlineLlmAllowed = false, override = onlineDefaultId)
            .resolve(task(routing = RoutingPolicy.DEFAULT, sensitiveData = true))

        assertTrue(result is AppResult.Success)
        assertEquals(ProviderId.LOCAL, (result as AppResult.Success).value.provider)
    }

    @Test
    fun `onlineFallback never returns a LOCAL provider`() = runBlocking {
        val fallback = router().onlineFallback(task(routing = RoutingPolicy.LOCAL_FIRST, sensitiveData = false))

        assertEquals(onlineDefaultId, fallback?.id)
        assertTrue(fallback?.provider != ProviderId.LOCAL)
    }

    @Test
    fun `onlineFallback still excludes LOCAL even when the global default is the local model`() = runBlocking {
        val fallback = router(defaultModelId = localModelId)
            .onlineFallback(task(routing = RoutingPolicy.LOCAL_FIRST, sensitiveData = false))

        assertTrue(fallback?.provider != ProviderId.LOCAL)
    }

    @Test
    fun `onlineFallback for a non-sensitive task ignores the privacy setting`() = runBlocking {
        val fallback = router(financeOnlineLlmAllowed = false)
            .onlineFallback(task(routing = RoutingPolicy.LOCAL_FIRST, sensitiveData = false))

        assertEquals(onlineDefaultId, fallback?.id)
    }

    @Test
    fun `onlineFallback for a sensitive task is blocked when privacy disallows online, not silently allowed`() = runBlocking {
        // Regression test: LlmService's fallback-after-local-failure path used to call
        // this with no privacy check at all, so a LOCAL_FIRST+sensitive task whose local
        // attempt failed would silently escape onto an online provider regardless of the
        // privacy toggle.
        val fallback = router(financeOnlineLlmAllowed = false)
            .onlineFallback(task(routing = RoutingPolicy.LOCAL_FIRST, sensitiveData = true))

        assertEquals(null, fallback)
    }

    @Test
    fun `onlineFallback for a sensitive task is allowed when the privacy setting permits it`() = runBlocking {
        val fallback = router(financeOnlineLlmAllowed = true)
            .onlineFallback(task(routing = RoutingPolicy.LOCAL_FIRST, sensitiveData = true))

        assertEquals(onlineDefaultId, fallback?.id)
    }
}
