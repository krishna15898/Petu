package com.mrperfectlyfine.petu.core.ai.provider.local

/** Close once and preserve a failed generation even if native cleanup also fails. */
internal inline fun <T> runLocalGeneration(
    generate: () -> T,
    close: (generationFailed: Boolean) -> Unit,
): T {
    var primaryFailure: Throwable? = null
    try {
        return generate()
    } catch (error: Throwable) {
        // Record and rethrow, including VM failures; never convert them to a result.
        primaryFailure = error
        throw error
    } finally {
        try {
            close(primaryFailure != null)
        } catch (error: Exception) {
            val primary = primaryFailure
            if (primary == null) throw error else if (primary !== error) primary.addSuppressed(error)
        } catch (error: LinkageError) {
            val primary = primaryFailure
            if (primary == null) throw error else if (primary !== error) primary.addSuppressed(error)
        }
    }
}
