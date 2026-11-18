package com.mrperfectlyfine.petu.core.ai.task

import com.mrperfectlyfine.petu.core.ai.provider.*
import com.mrperfectlyfine.petu.core.ai.provider.local.ModelManager
import com.mrperfectlyfine.petu.core.ai.settings.*
import com.mrperfectlyfine.petu.core.datastore.DataStoreFactory
import com.mrperfectlyfine.petu.core.common.AppError
import com.mrperfectlyfine.petu.core.common.AppResult
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.builtins.serializer
import org.junit.Assert.*
import org.junit.Test
import org.mockito.kotlin.*
import javax.inject.Provider

class MiniAppRoutingTest {
    private fun settings(): AiSettings {
        val factory = mock<DataStoreFactory>()
        whenever(factory.forFeature("ai")).thenReturn(AtomicPreferencesStore())
        whenever(factory.forFeature("settings")).thenReturn(AtomicPreferencesStore())
        return AiSettings(factory)
    }
    private fun task(app: AiMiniApp) = LlmTask("${app.id}.test", serializer = String.serializer(), miniApp = app)

    @Test fun `nutrition online and spends offline reach their own provider while pending work stays pinned`() = runBlocking {
        val settings = settings()
        settings.setDefaultModelId("gpt-6-sol")
        settings.setUseSameModelForAll(false, AiMiniApp.NUTRITION)
        settings.selectModel(AiMiniApp.SPENDS, "local-gemma4-e2b")
        val models = mock<ModelManager>()
        whenever(models.isDownloaded("local-gemma4-e2b")).thenReturn(true)
        val router = LlmRouter(settings, models)
        val policy = LocalAiExecutionPolicy(router, models)
        val pinned = checkNotNull(policy.readyModelId(task(AiMiniApp.SPENDS)))
        val called = mutableListOf<String>()
        val providers = listOf(ProviderId.OPENAI, ProviderId.LOCAL).associateWith { id ->
            Provider<LlmProvider> { object : LlmProvider {
                override val id = id
                override suspend fun generate(request: LlmRequest): AppResult<LlmResponse> {
                    called += request.model.id
                    return AppResult.Success(LlmResponse("\"ok\"", null))
                }
            } }
        }
        val service = LlmService(router, providers, mock(), mock())
        assertTrue(service.execute(task(AiMiniApp.NUTRITION), parts = listOf(LlmPart.Text("meal"))) is AppResult.Success)
        assertTrue(service.execute(task(AiMiniApp.SPENDS), parts = listOf(LlmPart.Text("transaction"))) is AppResult.Success)
        assertEquals(listOf("gpt-6-sol", "local-gemma4-e2b"), called)
        settings.selectModel(AiMiniApp.SPENDS, "gpt-6-sol")
        service.executeWithModelId(pinned, task(AiMiniApp.SPENDS), parts = listOf(LlmPart.Text("already queued")))
        assertEquals("local-gemma4-e2b", called.last())
        assertEquals("gpt-6-sol", policy.readyModelId(task(AiMiniApp.SPENDS))) // explicit retry
    }

    @Test fun `missing local weights or invalid mini-app choice never use the shared online model`() = runBlocking {
        val settings = settings()
        settings.restoreModelSelection(AiModelSelection("gpt-6-sol", false,
            mapOf(AiMiniApp.SPENDS to "local-gemma4-e2b")))
        val models = mock<ModelManager>()
        val router = LlmRouter(settings, models)
        assertNull(LocalAiExecutionPolicy(router, models).readyModelId(task(AiMiniApp.SPENDS)))
        settings.selectModel(AiMiniApp.SPENDS, "retired-model")
        val provider = mock<Provider<LlmProvider>>()
        val service = LlmService(router, mapOf(ProviderId.OPENAI to provider), mock(), mock())
        val failed = service.execute(task(AiMiniApp.SPENDS), parts = listOf(LlmPart.Text("private input"))) as AppResult.Failure
        assertEquals(AppError.Llm.InvalidModelSelection, failed.error)
        verifyNoInteractions(provider)
        assertEquals("gpt-6-sol", router.resolve(task(AiMiniApp.NUTRITION)).id)
    }
}
