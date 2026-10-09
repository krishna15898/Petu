package com.example.petu.core.ai.task

import com.example.petu.core.ai.catalog.ModelInfo
import com.example.petu.core.ai.provider.LlmPart
import com.example.petu.core.ai.provider.LlmProvider
import com.example.petu.core.ai.provider.LlmRequest
import com.example.petu.core.ai.provider.LlmResponse
import com.example.petu.core.ai.provider.ProviderId
import com.example.petu.core.ai.provider.local.ModelManager
import com.example.petu.core.ai.settings.AiSettings
import com.example.petu.core.common.AppError
import com.example.petu.core.common.AppResult
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.flowOf
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.any
import org.mockito.kotlin.whenever

@Serializable
private data class TestPayload(val value: String)

private class QueueProvider(
    override val id: ProviderId,
    private val replies: ArrayDeque<AppResult<LlmResponse>>,
) : LlmProvider {
    var calls = 0
    override suspend fun generate(request: LlmRequest): AppResult<LlmResponse> {
        calls++
        return replies.removeFirst()
    }
}

class LlmServiceTest {
    private val schema = buildJsonObject { put("type", "object") }
    private fun task(
        vararg capabilities: LlmCapability,
        routing: RoutingPolicy = RoutingPolicy.DEFAULT,
    ) = LlmTask(
        id = "test.task",
        serializer = TestPayload.serializer(),
        jsonSchema = schema,
        requiredCapabilities = capabilities.toSet(),
        routing = routing,
    )

    @Test
    fun `unknown restored global selection fails without calling any provider`() = runBlocking {
        val settings = mock<AiSettings>()
        whenever(settings.defaultModelId).thenReturn(flowOf("retired-provider-model"))
        whenever(settings.taskOverride(any())).thenReturn(flowOf("gemini-3.8-flash"))
        val router = LlmRouter(settings, mock<ModelManager>())
        val providers = ProviderId.entries.associateWith { QueueProvider(it, ArrayDeque()) }
        val service = LlmService(router, providers)

        val result = service.execute(task(), parts = listOf(LlmPart.Text("retained private input")))

        assertEquals(AppError.Llm.InvalidModelSelection, (result as AppResult.Failure).error)
        assertTrue(providers.values.all { it.calls == 0 })
    }

    @Test
    fun `unknown pinned selection fails without calling any provider`() = runBlocking {
        val providers = ProviderId.entries.associateWith { QueueProvider(it, ArrayDeque()) }
        val service = LlmService(mock<LlmRouter>(), providers)

        val result = service.executeWithModelId("retired-provider-model", task(), parts = listOf(LlmPart.Text("private input")))

        assertEquals(AppError.Llm.InvalidModelSelection, (result as AppResult.Failure).error)
        assertTrue(providers.values.all { it.calls == 0 })
    }

    @Test
    fun `vision task fails before invoking a text-only selected model`() = runBlocking {
        val router = mock<LlmRouter>()
        val selected = ModelInfo("local-test", ProviderId.LOCAL, "Local text model", supportsVision = false)
        val task = task(LlmCapability.VISION)
        whenever(router.resolve(task)).thenReturn(selected)
        val provider = QueueProvider(ProviderId.LOCAL, ArrayDeque())
        val service = LlmService(router, mapOf(ProviderId.LOCAL to provider))

        val result = service.execute(task, parts = listOf(LlmPart.Image(byteArrayOf(1, 2, 3))))

        assertTrue(result is AppResult.Failure)
        assertTrue((result as AppResult.Failure).error is AppError.Llm.UnsupportedCapability)
        assertEquals(0, provider.calls)
    }

    @Test
    fun `pinned model cannot bypass a LOCAL_ONLY task`() = runBlocking {
        val router = mock<LlmRouter>()
        val task = task(routing = RoutingPolicy.LOCAL_ONLY)
        val provider = QueueProvider(
            ProviderId.GEMINI,
            ArrayDeque(listOf(AppResult.Success(LlmResponse("""{"value":"should-not-run"}""", null)))),
        )
        val service = LlmService(router, mapOf(ProviderId.GEMINI to provider))

        val result = service.executeWithModelId(
            modelId = "gemini-2.5-flash",
            task = task,
            parts = listOf(LlmPart.Text("sensitive")),
        )

        assertTrue(result is AppResult.Failure)
        assertEquals(0, provider.calls)
    }

    @Test
    fun `local invalid JSON fails after one inference without a repair retry`() = runBlocking {
        val router = mock<LlmRouter>()
        val selected = ModelInfo("local-test", ProviderId.LOCAL, "Local model", supportsVision = false)
        val task = task()
        whenever(router.resolve(task)).thenReturn(selected)
        val provider = QueueProvider(
            ProviderId.LOCAL,
            ArrayDeque(
                listOf(
                    AppResult.Success(LlmResponse("not-json", null)),
                    AppResult.Success(LlmResponse("""{"value":"repaired"}""", null)),
                ),
            ),
        )
        val service = LlmService(router, mapOf(ProviderId.LOCAL to provider))

        val result = service.execute(task, parts = listOf(LlmPart.Text("hello")))

        assertTrue(result is AppResult.Failure && result.error is AppError.Llm.UnparseableOutput)
        assertEquals(1, provider.calls)
    }
}
