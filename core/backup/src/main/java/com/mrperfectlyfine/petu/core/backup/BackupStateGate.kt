package com.mrperfectlyfine.petu.core.backup

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.withContext
import kotlin.coroutines.AbstractCoroutineContextElement
import kotlin.coroutines.CoroutineContext

internal val BACKUP_RECOVERY_ARCHIVE_NAME = Regex("backup_rollback_[0-9a-f-]{36}\\.zip")

data class BackupStability(
    val restoring: Boolean = false,
    val recoveryRequired: Boolean = false,
    val generation: Long = 0,
    val message: String? = null,
) {
    val isStable: Boolean get() = !restoring && !recoveryRequired
}

open class BackupStateException(message: String, cause: Throwable? = null) : IllegalStateException(message, cause)
class BackupRecoveryRequiredException(message: String, cause: Throwable? = null) : BackupStateException(message, cause)
class BackupStaleCommandException : BackupStateException("Data changed during restore. Review it before trying again.")

/** Stable operations may coexist; snapshots and complete restores exclude them. */
@Singleton
class BackupStateGate @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private val prefs = context.getSharedPreferences("backup_restore_state", Context.MODE_PRIVATE)
    private var recoveryArchiveName = prefs.getString("archive", null)?.takeIf(BACKUP_RECOVERY_ARCHIVE_NAME::matches)
    private val admission = Mutex()
    private val exclusive = Mutex()
    private var exclusivePending = false
    private var activeOperations = 0
    private var stableAvailable = CompletableDeferred<Unit>().apply { complete(Unit) }
    private var operationsDrained = CompletableDeferred<Unit>().apply { complete(Unit) }
    private val mutableState = MutableStateFlow(BackupStability(
        generation = prefs.getLong("generation", 0),
        recoveryRequired = prefs.getBoolean("recovery_required", false),
        message = if (prefs.getBoolean("recovery_required", false))
            prefs.getString("message", null) ?: RECOVERY_MESSAGE else null,
    ))
    val state: StateFlow<BackupStability> = mutableState.asStateFlow()
    internal val recoveryDirectory: File get() = File(context.filesDir, "backup_restore")

    /** Capture before launching or enqueuing a user command, never from a suspended block. */
    fun captureCommandGeneration(): Long {
        val current = mutableState.value
        if (!current.isStable) throw BackupRecoveryRequiredException(current.message ?: RESTORING_MESSAGE)
        return current.generation
    }

    /** Carries a UI command fence across provider calls without holding a stable lease. */
    suspend fun <T> withCommandGeneration(expectedGeneration: Long, block: suspend () -> T): T =
        withContext(CommandGeneration(this, expectedGeneration)) { block() }

    /** Re-read live data in the block. A pre-restore command must pass its captured generation. */
    suspend fun <T> withStableState(expectedGeneration: Long? = null, block: suspend () -> T): T {
        val owned = currentOperation()
        val inherited = currentCoroutineContext()[CommandGeneration]?.takeIf { it.gate === this }?.generation
        val expected = expectedGeneration ?: inherited.takeUnless { owned?.exclusive == true }
        if (owned != null) {
            checkGeneration(expected, owned.generation)
            return block()
        }
        var admittedGeneration = 0L
        while (true) {
            val waitFor = admission.withLock {
                if (exclusivePending) stableAvailable else {
                    checkStable()
                    checkGeneration(expected)
                    admittedGeneration = mutableState.value.generation
                    if (activeOperations++ == 0) operationsDrained = CompletableDeferred()
                    null
                }
            }
            if (waitFor != null) { waitFor.await(); continue }
            try {
                return withOperation(block, generation = admittedGeneration)
            } finally {
                withContext(NonCancellable) {
                    admission.withLock {
                        if (--activeOperations == 0) operationsDrained.complete(Unit)
                    }
                }
            }
        }
    }

    internal suspend fun <T> withRestore(expectedGeneration: Long? = null, block: suspend () -> T): T =
        withExclusive(restoring = true, expectedGeneration = expectedGeneration, block = block)

    internal suspend fun <T> withSnapshot(expectedGeneration: Long? = null, block: suspend () -> T): T =
        withExclusive(restoring = false, expectedGeneration = expectedGeneration, block = block)

    private suspend fun <T> withExclusive(restoring: Boolean, expectedGeneration: Long?, block: suspend () -> T): T {
        check(currentOperation() == null) { "An exclusive backup operation cannot start inside a stable operation." }
        return exclusive.withLock {
            var admitted = false
            try {
                val drained = admission.withLock {
                    if (!restoring) checkStable()
                    val inherited = currentCoroutineContext()[CommandGeneration]?.takeIf { it.gate === this }?.generation
                    checkGeneration(expectedGeneration ?: inherited)
                    if (restoring) mutableState.value = mutableState.value.copy(restoring = true)
                    exclusivePending = true
                    stableAvailable = CompletableDeferred()
                    admitted = true
                    operationsDrained
                }
                drained.await()
                if (restoring) admission.withLock {
                    val nextGeneration = mutableState.value.generation + 1
                    check(prefs.edit().putLong("generation", nextGeneration).commit()) {
                        "Couldn't save restore generation."
                    }
                    mutableState.value = mutableState.value.copy(generation = nextGeneration)
                }
                withOperation(block, exclusiveOperation = true)
            } finally {
                if (admitted) withContext(NonCancellable) {
                    admission.withLock {
                        if (restoring) mutableState.value = mutableState.value.copy(restoring = false)
                        exclusivePending = false
                        stableAvailable.complete(Unit)
                    }
                }
            }
        }
    }

    private fun checkStable() {
        if (mutableState.value.recoveryRequired) throw BackupRecoveryRequiredException(
            mutableState.value.message ?: RECOVERY_MESSAGE,
        )
    }

    private fun checkGeneration(expected: Long?, actual: Long = mutableState.value.generation) {
        if (expected != null && expected != actual) throw BackupStaleCommandException()
    }

    /** Rollback retains the exclusive lock while nested repositories use its new scope. */
    internal suspend fun <T> withNonCancellableRestore(block: suspend () -> T): T {
        check(currentOperation()?.exclusive == true)
        return withContext(NonCancellable) { withOperation(block, exclusiveOperation = true) }
    }

    private suspend fun currentOperation(): Operation? {
        val context = currentCoroutineContext()
        val operation = context[Operation] ?: return null
        if (operation.gate !== this || !operation.active) return null
        val job = context[Job] ?: return null
        fun contains(owner: Job): Boolean = owner === job || owner.children.any(::contains)
        return operation.takeIf { it.owner?.let(::contains) == true }
    }

    private suspend fun <T> withOperation(
        block: suspend () -> T,
        exclusiveOperation: Boolean = false,
        generation: Long = mutableState.value.generation,
    ): T {
        val operation = Operation(this, generation, exclusiveOperation)
        return try {
            withContext(operation) {
                operation.owner = currentCoroutineContext()[Job]
                block()
            }
        } finally { operation.active = false }
    }

    private class Operation(val gate: BackupStateGate, val generation: Long, val exclusive: Boolean) : AbstractCoroutineContextElement(Key) {
        var owner: Job? = null
        @Volatile var active = true
        companion object Key : CoroutineContext.Key<Operation>
    }

    private class CommandGeneration(val gate: BackupStateGate, val generation: Long) :
        AbstractCoroutineContextElement(Key) {
        companion object Key : CoroutineContext.Key<CommandGeneration>
    }

    internal fun retainRecoveryArchive(file: File) {
        require(file.parentFile?.canonicalFile == recoveryDirectory.canonicalFile &&
            BACKUP_RECOVERY_ARCHIVE_NAME.matches(file.name) && file.isFile)
        recoveryArchiveName = file.name
        mutableState.value = mutableState.value.copy(recoveryRequired = true, message = RECOVERY_MESSAGE)
        try {
            check(prefs.edit().putBoolean("recovery_required", true).putString("archive", file.name)
                .putString("message", RECOVERY_MESSAGE).commit()) { "Couldn't save restore recovery state." }
        } catch (failure: Exception) {
            // No contributor has changed yet. A verified clear avoids unnecessary recovery.
            try { completeRestore() } catch (cleanupFailure: Exception) { failure.addSuppressed(cleanupFailure) }
            throw failure
        }
    }

    internal fun recoveryArchive(): File? = recoveryArchiveName?.let { File(recoveryDirectory, it) }

    internal fun completeRestore() {
        if (!prefs.edit().remove("recovery_required").remove("archive").remove("message").commit()) {
            // A failed commit may still have changed SharedPreferences memory.
            if (recoveryArchiveName != null) recoveryFailed(RECOVERY_MESSAGE)
            error("Couldn't finish restore recovery state.")
        }
        recoveryArchiveName = null
        mutableState.value = mutableState.value.copy(recoveryRequired = false, message = null)
    }

    internal fun recoveryFailed(message: String) {
        val editor = prefs.edit().putBoolean("recovery_required", true).putString("message", message)
        recoveryArchiveName?.let { editor.putString("archive", it) }
        check(editor.commit()) {
            "Couldn't save restore recovery failure."
        }
        mutableState.value = mutableState.value.copy(recoveryRequired = true, message = message)
    }

    private companion object {
        const val RESTORING_MESSAGE = "Restore is in progress. Wait before editing, sharing or exporting."
        const val RECOVERY_MESSAGE = "Restore recovery is required before editing, sharing or exporting."
    }
}
