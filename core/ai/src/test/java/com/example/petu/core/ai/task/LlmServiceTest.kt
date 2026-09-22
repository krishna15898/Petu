package com.example.petu.core.ai.task

import com.example.petu.core.ai.catalog.ModelCatalog
import com.example.petu.core.ai.catalog.ModelInfo
import com.example.petu.core.ai.provider.LlmPart
import com.example.petu.core.ai.provider.LlmProvider
import com.example.petu.core.ai.provider.LlmRequest
import com.example.petu.core.ai.provider.LlmResponse
import com.example.petu.core.ai.provider.ProviderId
import com.example.petu.core.common.AppError
import com.example.petu.core.common.AppResult
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.kotlin.mock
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
    private fun task(vararg capabilities: LlmCapability) = LlmTask(
        id = "test.task",
        serializer = TestPayload.serializer(),
        jsonSchema = schema,
        requiredCapabilities = capabilities.toSet(),
    )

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
    fun `durable execution uses the pinned local model instead of resolving again`() = runBlocking {
        val router = mock<LlmRouter>()
        val selected = ModelCatalog.models.first { it.provider == ProviderId.LOCAL }
        val task = task()
        val provider = QueueProvider(
            ProviderId.LOCAL,
            ArrayDeque(listOf(AppResult.Success(LlmResponse("""{"value":"pinned"}""", null)))),
        )
        val service = LlmService(router, mapOf(ProviderId.LOCAL to provider))

        val result = service.executeWithModelId(
            task = task,
            modelId = selected.id,
            parts = listOf(LlmPart.Text("hello")),
        )

        assertEquals(AppResult.Success(TestPayload("pinned")), result)
        assertEquals(1, provider.calls)
    }

    @Test
    fun `local invalid JSON gets one repair turn on the same model`() = runBlocking {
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

        assertEquals(AppResult.Success(TestPayload("repaired")), result)
        assertEquals(2, provider.calls)
    }
}
