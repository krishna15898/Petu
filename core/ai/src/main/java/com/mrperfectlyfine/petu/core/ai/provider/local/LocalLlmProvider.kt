package com.mrperfectlyfine.petu.core.ai.provider.local

import android.content.Context
import android.os.Build
import com.mrperfectlyfine.petu.core.ai.provider.LlmPart
import com.mrperfectlyfine.petu.core.ai.provider.LlmProvider
import com.mrperfectlyfine.petu.core.ai.provider.LlmRequest
import com.mrperfectlyfine.petu.core.ai.provider.LlmResponse
import com.mrperfectlyfine.petu.core.ai.provider.ProviderId
import com.mrperfectlyfine.petu.core.common.AppError
import com.mrperfectlyfine.petu.core.common.AppResult
import com.mrperfectlyfine.petu.core.common.LocalExecutionStage
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.ResponseFormat
import com.google.ai.edge.litertlm.ThinkingConfig
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.ExperimentalApi
import com.google.ai.edge.litertlm.ExperimentalFlags
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import java.util.concurrent.Executors
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Wraps LiteRT-LM (ADR-004) behind the same [LlmProvider] SPI online providers use.
 * Engine init is slow (the LiteRT-LM docs say up to ~10s) and CPU-heavy, so it's
 * created lazily on first use and kept alive for the process lifetime rather than
 * per-request - even the small catalog models have a meaningful load cost, and
 * reloading the larger ~1-2GB options on every call would make local inference unusable. Runs behind its own single-thread dispatcher per ADR-004's stated risk
 * mitigation, so a slow/stuck local generation can't starve other coroutines.
 */
@Singleton
class LocalLlmProvider @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val modelManager: ModelManager,
) : LlmProvider {

    override val id: ProviderId = ProviderId.LOCAL

    private val inferenceDispatcher = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private val generationMutex = Mutex()
    private val engineMutex = Mutex()
    private var engine: Engine? = null
    private var loadedModelId: String? = null
    private var loadedVision = false

    override suspend fun generate(request: LlmRequest): AppResult<LlmResponse> =
        generationMutex.withLock {
            generateSerially(request)
        }

    private suspend fun generateSerially(request: LlmRequest): AppResult<LlmResponse> {
        if (!modelManager.isRuntimeCompatible) {
            return AppResult.Failure(AppError.Llm.IncompatibleLocalRuntime)
        }
        if (isLikelyEmulator()) {
            // LiteRT-LM's XNNPACK delegate crashes with SIGILL on Android Studio's ARM64
            // emulator images (CPU feature detection picks a SIMD kernel the emulated CPU
            // reports but doesn't actually execute correctly) - a native crash that kills
            // the whole process before any Kotlin try/catch, including this function's own
            // below, ever runs. Refusing to attempt engine init here instead converts that
            // into the same LocalModelUnavailable failure a real not-yet-downloaded model
            // produces - callers already treat any failure as "no result" (e.g. finance
            // categorization falls back to Category.OTHER) rather than crashing the app.
            // No-op on a real device.
            return AppResult.Failure(AppError.Llm.LocalModelUnavailable)
        }

        var stage = LocalExecutionStage.MODEL
        return try {
            val modelFile = modelManager.localModelFile(request.model.id)
                ?: return AppResult.Failure(AppError.Llm.LocalModelUnavailable)
            stage = LocalExecutionStage.REQUEST
            val contents = Contents.of(localMessageParts<Content>(
                request.parts, request.model.supportsVision, Content::Text, Content::ImageBytes,
            ))
            withContext(inferenceDispatcher) {
                stage = LocalExecutionStage.MODEL
                val engine = engineFor(request.model.id, modelFile.path, needsLocalVision(request.parts))
                // Engine loading itself has no cancellation API; do not start generation
                // if deletion/cancellation happened while it was loading.
                currentCoroutineContext().ensureActive()
                stage = LocalExecutionStage.REQUEST
                val systemInstruction = buildSystemInstruction(request.system, request.jsonSchema)
                val responseFormat = request.jsonSchema?.let { ResponseFormat.json(localResponseSchema(it).toString()) }

                // Conversation is AutoCloseable, not java.io.Closeable, so the stdlib's
                // Closeable-bound `use {}` doesn't apply here - close manually instead.
                val conversation = engine.createConversation(
                    ConversationConfig(
                        systemInstruction = systemInstruction?.let { Contents.of(it) },
                        enableResponseFormat = responseFormat != null,
                        // JSON constraints apply to the final answer, not a
                        // model's optional thought-channel preface.
                        thinkingConfig = responseFormat?.let { ThinkingConfig(enableThinking = false) },
                        maxOutputToken = request.maxOutputTokens,
                        samplerConfig = responseFormat?.let { SamplerConfig(topK = 1, topP = 1.0, temperature = 0.0) },
                    ),
                )
                stage = LocalExecutionStage.GENERATION
                val text = runLocalGeneration(generate = {
                    awaitLocalGeneration(generate = {
                        conversation.sendMessage(contents, responseFormat = responseFormat,
                            maxOutputToken = request.maxOutputTokens,
                            thinkingConfig = responseFormat?.let { ThinkingConfig(enableThinking = false) })
                            .contents.contents.filterIsInstance<Content.Text>()
                            .joinToString(separator = "") { it.text }
                    })
                }, close = { generationFailed ->
                    // Cleanup must not replace the original generation/cancellation failure.
                    if (!generationFailed) stage = LocalExecutionStage.CLEANUP
                    conversation.close()
                })

                AppResult.Success(LlmResponse(text = text, usage = null))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppResult.Failure(localExecutionFailure(request.model.displayName, stage, e))
        } catch (e: LinkageError) {
            AppResult.Failure(localExecutionFailure(request.model.displayName, stage, e))
        }
    }

    // Keep instructions consistent with the schema used by LiteRT-LM's constrained
    // decoder. LlmService still validates the result; a failure never retries or
    // falls back to unconstrained generation.
    private fun buildSystemInstruction(system: String?, jsonSchema: JsonObject?): String? {
        // The decoder already receives the schema. Repeating it consumes the small
        // bundles' context and can make models copy example values instead of the input.
        val schemaInstruction = jsonSchema?.let { "Return compact JSON only, following the requested structure." }
        return listOfNotNull(system, schemaInstruction).takeIf { it.isNotEmpty() }?.joinToString(separator = "\n\n")
    }

    // Standard, widely-used Android emulator heuristic (covers both the classic
    // goldfish/generic AVDs and the modern "ranchu"/sdk_gphone Android Studio images).
    // A heuristic, not a guarantee - a false positive just means a real device fails
    // gracefully instead of running local inference it could have handled, which is a
    // far better outcome than the crash this exists to avoid.
    private fun isLikelyEmulator(): Boolean =
        Build.FINGERPRINT.startsWith("generic") ||
            Build.FINGERPRINT.startsWith("unknown") ||
            Build.HARDWARE.contains("goldfish") ||
            Build.HARDWARE.contains("ranchu") ||
            Build.MODEL.contains("Emulator") ||
            Build.MODEL.contains("Android SDK built for") ||
            Build.PRODUCT.contains("sdk_gphone") ||
            Build.PRODUCT.contains("google_sdk") ||
            Build.MANUFACTURER == "Genymotion" ||
            (Build.BRAND.startsWith("generic") && Build.DEVICE.startsWith("generic"))

    @OptIn(ExperimentalApi::class)
    private suspend fun engineFor(modelId: String, modelPath: String, needsVision: Boolean): Engine = engineMutex.withLock {
        val current = engine
        if (current != null && canReuseLocalEngine(loadedModelId, loadedVision, modelId, needsVision)) return current

        engine = null
        loadedModelId = null
        current?.close()
        // MTP speculative decoding does not preserve constrained grammar state on
        // the pinned SDK (upstream #3944). Read by the SDK during engine construction.
        ExperimentalFlags.enableSpeculativeDecoding = false
        val newEngine = Engine(
            EngineConfig(modelPath = modelPath, backend = Backend.CPU(),
                visionBackend = if (needsVision) Backend.CPU() else null,
                cacheDir = context.cacheDir.path),
        )
        newEngine.initialize()
        engine = newEngine
        loadedModelId = modelId
        loadedVision = needsVision
        newEngine
    }
}

/** Keep images and their order intact; never silently downgrade a photo to text analysis. */
internal fun <T> localMessageParts(
    parts: List<LlmPart>,
    supportsVision: Boolean,
    text: (String) -> T,
    image: (ByteArray) -> T,
): List<T> {
    // Nutrition photos carry instructions in the system prompt and only an image here.
    require(parts.any { it is LlmPart.Image || it is LlmPart.Text && it.text.isNotBlank() }) {
        "Local provider received no content"
    }
    require(supportsVision || parts.none { it is LlmPart.Image }) { "The selected local model supports text only" }
    return parts.map { part ->
        when (part) {
            is LlmPart.Text -> text(part.text)
            is LlmPart.Image -> image(part.jpegBytes)
        }
    }
}
