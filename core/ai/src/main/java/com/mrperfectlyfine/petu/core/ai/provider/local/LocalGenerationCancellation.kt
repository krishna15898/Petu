package com.mrperfectlyfine.petu.core.ai.provider.local

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * The pinned SDK has no verified cancellation path for synchronous inference.
 * Keep the blocking call on the dedicated inference thread until it returns, then
 * discard its result/failure if the caller was cancelled. Never close a live native
 * conversation or poison its session by issuing async-only CancelProcess here.
 */
internal suspend fun awaitLocalGeneration(generate: () -> String): String {
    currentCoroutineContext().ensureActive()
    val result = try {
        generate()
    } catch (error: Exception) {
        currentCoroutineContext().ensureActive()
        throw error
    } catch (error: LinkageError) {
        currentCoroutineContext().ensureActive()
        throw error
    }
    currentCoroutineContext().ensureActive()
    return result
}
