package com.mrperfectlyfine.petu.core.ai.task

import com.mrperfectlyfine.petu.core.ai.catalog.ModelInfo
import com.mrperfectlyfine.petu.core.ai.provider.ProviderId
import com.mrperfectlyfine.petu.core.ai.provider.local.ModelManager
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.serializer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

class LocalAiExecutionPolicyTest {

    private val task = LlmTask(
        id = "test.background",
        serializer = String.serializer(),
    )

    @Test
    fun `returns local model id only when the resolved model is downloaded`() = runBlocking {
        val router = mock<LlmRouter>()
        val manager = mock<ModelManager>()
        val local = ModelInfo("local-qwen3-0.6b-direct", ProviderId.LOCAL, "Local", supportsVision = false)
        whenever(router.resolve(task)).thenReturn(local)
        whenever(manager.isDownloaded(local.id)).thenReturn(true)

        val result = LocalAiExecutionPolicy(router, manager).readyLocalModelId(task)

        assertEquals(local.id, result)
    }

    @Test
    fun `online selection stays on synchronous path`() = runBlocking {
        val router = mock<LlmRouter>()
        val manager = mock<ModelManager>()
        whenever(router.resolve(task)).thenReturn(
            ModelInfo("gemini-2.5-flash", ProviderId.GEMINI, "Gemini", supportsVision = true),
        )

        assertNull(LocalAiExecutionPolicy(router, manager).readyLocalModelId(task))
    }

    @Test
    fun `durable work pins selected online model without requiring local weights`() = runBlocking {
        val router = mock<LlmRouter>()
        val manager = mock<ModelManager>()
        val online = ModelInfo("gemini-3.8-flash", ProviderId.GEMINI, "Gemini", supportsVision = true)
        whenever(router.resolve(task)).thenReturn(online)
        assertEquals(online.id, LocalAiExecutionPolicy(router, manager).readyModelId(task))
    }

    @Test
    fun `undownloaded local model is not queued into durable work`() = runBlocking {
        val router = mock<LlmRouter>()
        val manager = mock<ModelManager>()
        val local = ModelInfo("local-qwen3-0.6b-direct", ProviderId.LOCAL, "Local", supportsVision = false)
        whenever(router.resolve(task)).thenReturn(local)
        whenever(manager.isDownloaded(local.id)).thenReturn(false)

        assertNull(LocalAiExecutionPolicy(router, manager).readyLocalModelId(task))
        assertNull(LocalAiExecutionPolicy(router, manager).readyModelId(task))
    }
}
