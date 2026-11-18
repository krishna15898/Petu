package com.mrperfectlyfine.petu.core.ai.task

import com.mrperfectlyfine.petu.core.ai.catalog.ModelInfo
import com.mrperfectlyfine.petu.core.ai.catalog.ModelCatalog
import com.mrperfectlyfine.petu.core.ai.prompt.AiPromptOverride
import com.mrperfectlyfine.petu.core.ai.prompt.AiPromptStore
import com.mrperfectlyfine.petu.core.ai.provider.LlmPart
import com.mrperfectlyfine.petu.core.ai.provider.LlmProvider
import com.mrperfectlyfine.petu.core.ai.provider.LlmRequest
import com.mrperfectlyfine.petu.core.ai.provider.LlmResponse
import com.mrperfectlyfine.petu.core.ai.provider.ProviderId
import com.mrperfectlyfine.petu.core.ai.provider.local.ModelManager
import com.mrperfectlyfine.petu.core.ai.settings.AiSettings
import com.mrperfectlyfine.petu.core.common.AppError
import com.mrperfectlyfine.petu.core.common.AppResult
import com.mrperfectlyfine.petu.core.common.LocalExecutionStage
import com.mrperfectlyfine.petu.core.common.LocalRuntimeStatus
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.flowOf
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.any
import org.mockito.kotlin.whenever
import javax.inject.Provider
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@Serializable
private data class TestPayload(val value: String)

private class QueueProviderFactory(
    private val id: ProviderId,
    private val replies: ArrayDeque<AppResult<LlmResponse>>,
) : Provider<LlmProvider> {
    var creations = 0
    var calls = 0
    val requests = mutableListOf<LlmRequest>()
    override fun get(): LlmProvider {
        creations++
        return object : LlmProvider {
            override val id = this@QueueProviderFactory.id
            override suspend fun generate(request: LlmRequest): AppResult<LlmResponse> {
                calls++
                requests += request
                return replies.removeFirst()
            }
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE, application = android.app.Application::class)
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

    @Test fun customPromptPersistsAndBothExecutionPathsKeepTheOutputRules() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val prompts = AiPromptStore(context)
        val task = task().copy(prompt = AiPrompt("Test task", 2, "Built-in instructions", "Return JSON."))
        val custom = AiPromptOverride(task.id, "Custom instructions", 1)
        val model = checkNotNull(ModelCatalog.find("gemini-2.5-flash"))
        val router = mock<LlmRouter>()
        whenever(router.resolve(task)).thenReturn(model)
        val responses = List(3) { AppResult.Success(LlmResponse("""{"value":"ok"}""", null)) }
        val factory = QueueProviderFactory(model.provider, ArrayDeque(responses))
        val service = LlmService(router, mapOf(model.provider to factory), mock(), prompts)
        val parts = listOf(LlmPart.Text("Test input"))

        service.execute(task, parts = parts)
        prompts.save(custom)
        assertEquals(custom, AiPromptStore(context).get(task.id))
        service.executeWithModelId(model.id, task, system = "Saved rule", parts = parts)
        prompts.reset(task.id)
        service.execute(task, parts = parts)

        assertEquals(
            listOf(
                "Built-in instructions\n\nReturn JSON.",
                "Custom instructions\n\nSaved rule\n\nReturn JSON.",
                "Built-in instructions\n\nReturn JSON.",
            ),
            factory.requests.map { it.system },
        )
        assertTrue(factory.requests.all { it.parts == parts && it.jsonSchema == schema })
    }

    @Test fun timingCacheWriteFailureCannotDiscardAnOtherwiseSuccessfulAiResult() = runBlocking {
        val timings = mock<com.mrperfectlyfine.petu.core.ai.timing.ModelRunTimings>()
        whenever(timings.record(any(), any(), any(), any())).thenAnswer { throw java.io.IOException("Synthetic storage failure") }
        val factory = QueueProviderFactory(ProviderId.GEMINI, ArrayDeque(listOf(AppResult.Success(LlmResponse("{\"value\":\"retained\"}", null)))))
        val service = LlmService(mock(), mapOf(ProviderId.GEMINI to factory), timings, mock())
        assertEquals(AppResult.Success(TestPayload("retained")), service.executeWithModelId("gemini-2.5-flash", task(), parts = listOf(LlmPart.Text("Synthetic input"))))
        assertEquals(1, factory.calls)
    }

    @Test fun localAndOnlineCallsRecordOneCompletedTimingEachIncludingDecodeFailures() = runBlocking {
        for (id in listOf("local-gemma4-e2b", "gemini-2.5-flash")) {
            val model = checkNotNull(ModelCatalog.find(id))
            val timings = mock<com.mrperfectlyfine.petu.core.ai.timing.ModelRunTimings>()
            val factory = QueueProviderFactory(model.provider, ArrayDeque(listOf(AppResult.Success(LlmResponse("{\"value\":\"ok\"}", null)), AppResult.Success(LlmResponse("invalid-json", null)))))
            val service = LlmService(mock(), mapOf(model.provider to factory), timings, mock())
            service.executeWithModelId(id, task(), parts = listOf(LlmPart.Text("Synthetic input")))
            service.executeWithModelId(id, task(), parts = listOf(LlmPart.Text("Synthetic input")))
            org.mockito.kotlin.verify(timings).record(org.mockito.kotlin.eq(id), org.mockito.kotlin.eq("test.task"), org.mockito.kotlin.argThat { this >= 0 }, org.mockito.kotlin.eq(true))
            org.mockito.kotlin.verify(timings).record(org.mockito.kotlin.eq(id), org.mockito.kotlin.eq("test.task"), org.mockito.kotlin.argThat { this >= 0 }, org.mockito.kotlin.eq(false))
        }
    }

    @Test
    fun `unknown restored global selection fails without calling any provider`() = runBlocking {
        val settings = mock<AiSettings>()
        whenever(settings.defaultModelId).thenReturn(flowOf("retired-provider-model"))
        whenever(settings.taskOverride(any())).thenReturn(flowOf("gemini-3.8-flash"))
        val router = LlmRouter(settings, mock<ModelManager>())
        val providers = ProviderId.entries.associateWith { QueueProviderFactory(it, ArrayDeque()) }
        val service = LlmService(router, providers, mock(), mock())

        val result = service.execute(task(), parts = listOf(LlmPart.Text("retained private input")))

        assertEquals(AppError.Llm.InvalidModelSelection, (result as AppResult.Failure).error)
        assertTrue(providers.values.all { it.calls == 0 })
        assertTrue(providers.values.all { it.creations == 0 })
    }

    @Test
    fun `unknown pinned selection fails without calling any provider`() = runBlocking {
        val providers = ProviderId.entries.associateWith { QueueProviderFactory(it, ArrayDeque()) }
        val service = LlmService(mock<LlmRouter>(), providers, mock(), mock())

        val result = service.executeWithModelId("retired-provider-model", task(), parts = listOf(LlmPart.Text("private input")))

        assertEquals(AppError.Llm.InvalidModelSelection, (result as AppResult.Failure).error)
        assertTrue(providers.values.all { it.calls == 0 })
        assertTrue(providers.values.all { it.creations == 0 })
    }

    @Test
    fun `vision task fails before invoking a text-only selected model`() = runBlocking {
        val router = mock<LlmRouter>()
        val selected = ModelInfo("local-test", ProviderId.LOCAL, "Local text model", supportsVision = false)
        val task = task(LlmCapability.VISION)
        whenever(router.resolve(task)).thenReturn(selected)
        val provider = QueueProviderFactory(ProviderId.LOCAL, ArrayDeque())
        val service = LlmService(router, mapOf(ProviderId.LOCAL to provider), mock(), mock())

        val result = service.execute(task, parts = listOf(LlmPart.Image(byteArrayOf(1, 2, 3))))

        assertTrue(result is AppResult.Failure)
        assertTrue((result as AppResult.Failure).error is AppError.Llm.UnsupportedCapability)
        assertEquals(0, provider.calls)
        assertEquals(0, provider.creations)
    }

    @Test
    fun `pinned model cannot bypass a LOCAL_ONLY task`() = runBlocking {
        val router = mock<LlmRouter>()
        val task = task(routing = RoutingPolicy.LOCAL_ONLY)
        val provider = QueueProviderFactory(
            ProviderId.GEMINI,
            ArrayDeque(listOf(AppResult.Success(LlmResponse("""{"value":"should-not-run"}""", null)))),
        )
        val service = LlmService(router, mapOf(ProviderId.GEMINI to provider), mock(), mock())

        val result = service.executeWithModelId(
            modelId = "gemini-2.5-flash",
            task = task,
            parts = listOf(LlmPart.Text("sensitive")),
        )

        assertTrue(result is AppResult.Failure)
        assertEquals(0, provider.calls)
        assertEquals(0, provider.creations)
    }

    @Test
    fun `local invalid JSON fails after one inference without a repair retry`() = runBlocking {
        val router = mock<LlmRouter>()
        val selected = ModelInfo("local-test", ProviderId.LOCAL, "Local model", supportsVision = false)
        val task = task()
        whenever(router.resolve(task)).thenReturn(selected)
        val provider = QueueProviderFactory(
            ProviderId.LOCAL,
            ArrayDeque(
                listOf(
                    AppResult.Success(LlmResponse("not-json", null)),
                    AppResult.Success(LlmResponse("""{"value":"repaired"}""", null)),
                ),
            ),
        )
        val service = LlmService(router, mapOf(ProviderId.LOCAL to provider), mock(), mock())

        val result = service.execute(task, parts = listOf(LlmPart.Text("hello")))

        assertTrue(result is AppResult.Failure && result.error is AppError.Llm.UnparseableOutput)
        assertEquals(1, provider.calls)
        assertEquals(1, provider.creations)
    }

    @Test
    fun `local constraint failure retains exact schema and input without retry or another provider`() = runBlocking {
        val error = AppError.Unexpected(IllegalStateException("Constraint creation failed"))
        val local = QueueProviderFactory(ProviderId.LOCAL, ArrayDeque(listOf(AppResult.Failure(error))))
        val online = QueueProviderFactory(ProviderId.GEMINI, ArrayDeque())
        val service = LlmService(mock<LlmRouter>(), mapOf(ProviderId.LOCAL to local, ProviderId.GEMINI to online), mock(), mock())
        val input = listOf(LlmPart.Text("Synthetic meal"))

        val result = service.executeWithModelId("local-gemma4-e2b", task().copy(maxOutputTokens = 123),
            system = "Return typed JSON", parts = input)

        assertEquals(AppResult.Failure(error), result)
        assertEquals(1, local.calls)
        assertEquals(schema, local.requests.single().jsonSchema)
        assertEquals(input, local.requests.single().parts)
        assertEquals("Return typed JSON", local.requests.single().system)
        assertEquals(123, local.requests.single().maxOutputTokens)
        assertEquals(0, online.creations)
        assertEquals(0, online.calls)
    }

    @Test
    fun `valid selected model initializes only its provider after routing`() = runBlocking {
        val router = mock<LlmRouter>()
        val task = task()
        whenever(router.resolve(task)).thenReturn(ModelInfo("gemini-test", ProviderId.GEMINI, "Selected model", false))
        val providers = ProviderId.entries.associateWith {
            QueueProviderFactory(it, ArrayDeque(listOf(AppResult.Success(LlmResponse("""{"value":"selected"}""", null)))))
        }
        val service = LlmService(router, providers, mock(), mock())
        assertTrue(providers.values.all { it.creations == 0 })

        val result = service.execute(task, parts = listOf(LlmPart.Text("explicit input")))

        assertEquals(AppResult.Success(TestPayload("selected")), result)
        assertEquals(1, providers.getValue(ProviderId.GEMINI).creations)
        assertEquals(1, providers.getValue(ProviderId.GEMINI).calls)
        assertTrue(providers.filterKeys { it != ProviderId.GEMINI }.values.all { it.creations == 0 && it.calls == 0 })
    }

    @Test
    fun `pinned model initializes only its provider without resolving current selection`() = runBlocking {
        val router = mock<LlmRouter>()
        val providers = ProviderId.entries.associateWith {
            QueueProviderFactory(it, ArrayDeque(listOf(AppResult.Success(LlmResponse("""{"value":"pinned"}""", null)))))
        }
        val service = LlmService(router, providers, mock(), mock())

        val result = service.executeWithModelId("gemini-2.5-flash", task(), parts = listOf(LlmPart.Text("pinned input")))

        assertEquals(AppResult.Success(TestPayload("pinned")), result)
        assertEquals(1, providers.getValue(ProviderId.GEMINI).creations)
        assertEquals(1, providers.getValue(ProviderId.GEMINI).calls)
        assertTrue(providers.filterKeys { it != ProviderId.GEMINI }.values.all { it.creations == 0 && it.calls == 0 })
        org.mockito.kotlin.verifyNoInteractions(router)
    }

    @Test
    fun `selected provider initialization failure is surfaced without initializing a replacement`() = runBlocking {
        val error = IllegalStateException("Selected provider initialization failed")
        var selectedCreations = 0
        var replacementCreations = 0
        val selected = Provider<LlmProvider> { selectedCreations++; throw error }
        val replacement = Provider<LlmProvider> { replacementCreations++; throw IllegalStateException("Replacement must not initialize") }
        val service = LlmService(mock<LlmRouter>(), mapOf(ProviderId.GEMINI to selected, ProviderId.OPENAI to replacement), mock(), mock())

        val result = service.executeWithModelId("gemini-2.5-flash", task(), parts = listOf(LlmPart.Text("retained input")))

        assertEquals(AppResult.Failure(AppError.Unexpected(error)), result)
        assertEquals(1, selectedCreations)
        assertEquals(0, replacementCreations)
    }

    private fun serviceWithThrowingLocalProvider(error: Throwable, duringConstruction: Boolean, timings: com.mrperfectlyfine.petu.core.ai.timing.ModelRunTimings = mock()): LlmService {
        var creations = 0
        var calls = 0
        val selected = Provider<LlmProvider> {
            if (++creations > 1) throw AssertionError("Must not retry provider construction")
            if (duringConstruction) throw error
            object : LlmProvider {
                override val id = ProviderId.LOCAL
                override suspend fun generate(request: LlmRequest): AppResult<LlmResponse> {
                    if (++calls > 1) throw AssertionError("Must not retry generation")
                    throw error
                }
            }
        }
        val replacement = Provider<LlmProvider> { throw AssertionError("Must not initialize a replacement") }
        return LlmService(mock<LlmRouter>(), mapOf(ProviderId.LOCAL to selected, ProviderId.GEMINI to replacement), timings, mock())
    }

    @Test
    fun `local runtime linkage failure during creation or generation is a failed task`() = runBlocking {
        for (duringConstruction in listOf(true, false)) {
            val error = UnsatisfiedLinkError("Synthetic missing runtime symbol")
            val service = serviceWithThrowingLocalProvider(error, duringConstruction)
            val result = service.executeWithModelId(
                "local-qwen3-0.6b-direct", task(), parts = listOf(LlmPart.Text("Synthetic retained input")),
            )
            assertEquals(AppResult.Failure(AppError.Llm.LocalExecutionFailure(
                ModelCatalog.find("local-qwen3-0.6b-direct")!!.displayName,
                if (duringConstruction) LocalExecutionStage.PROVIDER else LocalExecutionStage.GENERATION,
                LocalRuntimeStatus.LINKAGE,
            )), result)
        }
    }

    @Test
    fun `exception thrown by generation is surfaced as a failed task`() = runBlocking {
        val error = IllegalStateException("Synthetic generation failure")
        val service = serviceWithThrowingLocalProvider(error, duringConstruction = false)
        val result = service.executeWithModelId(
            "local-qwen3-0.6b-direct", task(), parts = listOf(LlmPart.Text("Synthetic retained input")),
        )
        assertEquals(AppResult.Failure(AppError.Llm.LocalExecutionFailure(
            ModelCatalog.find("local-qwen3-0.6b-direct")!!.displayName,
            LocalExecutionStage.GENERATION, LocalRuntimeStatus.UNKNOWN,
        )), result)
    }

    @Test
    fun `cancellation during provider creation or generation propagates unchanged`() {
        for (duringConstruction in listOf(true, false)) {
            val cancelled = CancellationException("Synthetic cancellation")
            val timings = mock<com.mrperfectlyfine.petu.core.ai.timing.ModelRunTimings>()
            val service = serviceWithThrowingLocalProvider(cancelled, duringConstruction, timings)
            val thrown = assertThrows(CancellationException::class.java) {
                runBlocking {
                    service.executeWithModelId(
                        "local-qwen3-0.6b-direct", task(), parts = listOf(LlmPart.Text("Synthetic input")),
                    )
                }
            }
            assertSame(cancelled, thrown)
            org.mockito.kotlin.verifyNoInteractions(timings)
        }
    }

    @Test
    fun `VM failures are not disguised as recoverable task failures`() {
        val fatal = OutOfMemoryError("Synthetic VM failure")
        val service = serviceWithThrowingLocalProvider(fatal, duringConstruction = false)
        val thrown = assertThrows(OutOfMemoryError::class.java) {
            runBlocking {
                service.executeWithModelId(
                    "local-qwen3-0.6b-direct", task(), parts = listOf(LlmPart.Text("Synthetic input")),
                )
            }
        }
        assertSame(fatal, thrown)
    }
}
