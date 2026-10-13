package com.example.petu.core.ai.provider.local

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Keep the conversation/engine owned until the native terminal callback, even on cancellation. */
internal suspend fun awaitLocalGeneration(
    start: (onText: (String) -> Unit, onDone: () -> Unit, onError: (Throwable) -> Unit) -> Unit,
    cancel: () -> Unit,
): String {
    currentCoroutineContext().ensureActive()
    val terminal = CompletableDeferred<Result<String>>()
    val text = StringBuilder()
    start(
        { chunk -> text.append(chunk) },
        { terminal.complete(Result.success(text.toString())) },
        { error -> terminal.complete(Result.failure(error)) },
    )
    try {
        return terminal.await().getOrThrow()
    } catch (cancelled: CancellationException) {
        withContext(NonCancellable) {
            if (!terminal.isCompleted) {
                try {
                    cancel()
                } catch (error: Exception) {
                    cancelled.addSuppressed(error)
                } catch (error: LinkageError) {
                    cancelled.addSuppressed(error)
                }
                // Never close a live native conversation or admit the next generation early.
                terminal.await()
            }
        }
        throw cancelled
    }
}
