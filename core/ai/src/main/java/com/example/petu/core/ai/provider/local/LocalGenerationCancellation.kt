package com.example.petu.core.ai.provider.local

import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Invoke synchronous inference on the caller's dedicated inference thread. The suspension
 * block cannot exit until native returns, so cancellation never releases ownership early.
 * Cancellation handlers run on the cancelling thread and can stop the blocked native call.
 * Avoid LiteRT 0.17.1's single-use async terminal-callback hang (upstream issue #3266).
 */
internal suspend fun awaitLocalGeneration(
    generate: () -> String,
    cancel: () -> Unit,
): String = suspendCancellableCoroutine { continuation ->
    val cancellationGate = Any()
    var running = false
    continuation.invokeOnCancellation { cause ->
        synchronized(cancellationGate) {
            if (running) {
                try {
                    cancel()
                } catch (error: Exception) {
                    cause?.addSuppressed(error)
                } catch (error: LinkageError) {
                    cause?.addSuppressed(error)
                }
            }
        }
    }
    val admitted = synchronized(cancellationGate) {
        continuation.isActive.also { running = it }
    }
    if (admitted) {
        try {
            val result = generate()
            // Finish any concurrent cancellation call before cleanup may close the handle.
            synchronized(cancellationGate) { running = false }
            continuation.resume(result)
        } catch (error: Exception) {
            synchronized(cancellationGate) { running = false }
            continuation.resumeWithException(error)
        } catch (error: LinkageError) {
            synchronized(cancellationGate) { running = false }
            continuation.resumeWithException(error)
        } finally {
            synchronized(cancellationGate) { running = false }
        }
    }
}
