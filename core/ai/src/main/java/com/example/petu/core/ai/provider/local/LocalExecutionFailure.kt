package com.example.petu.core.ai.provider.local

import com.example.petu.core.common.AppError
import com.example.petu.core.common.LocalExecutionStage
import com.example.petu.core.common.LocalRuntimeStatus
import kotlinx.coroutines.CancellationException

/** Retain the failure boundary and SDK status, never its raw message or request contents. */
internal fun localExecutionFailure(
    modelName: String,
    stage: LocalExecutionStage,
    error: Throwable,
): AppError.Llm.LocalExecutionFailure {
    if (error is CancellationException) throw error
    var cause: Throwable? = error
    var status = LocalRuntimeStatus.UNKNOWN
    // SDKs can wrap a native status. Bound traversal even for cyclic cause chains.
    repeat(8) {
        val current = cause ?: return@repeat
        if (current is CancellationException) throw current
        if (current is VirtualMachineError) throw current
        if (current is LinkageError) {
            status = LocalRuntimeStatus.LINKAGE
            return AppError.Llm.LocalExecutionFailure(modelName, stage, status)
        }
        if (status == LocalRuntimeStatus.UNKNOWN) {
            val code = NATIVE_STATUS.find(current.message.orEmpty())?.groupValues?.get(1)
            status = LocalRuntimeStatus.entries.firstOrNull { it.name == code } ?: status
        }
        cause = current.cause
    }
    return AppError.Llm.LocalExecutionFailure(modelName, stage, status)
}

private val NATIVE_STATUS = Regex(
    "^(?:Failed to [^:\\r\\n]{1,80}:\\s*)?" +
        "(CANCELLED|INVALID_ARGUMENT|DEADLINE_EXCEEDED|NOT_FOUND|ALREADY_EXISTS|" +
        "PERMISSION_DENIED|UNAUTHENTICATED|RESOURCE_EXHAUSTED|FAILED_PRECONDITION|" +
        "ABORTED|OUT_OF_RANGE|UNIMPLEMENTED|INTERNAL|UNAVAILABLE|DATA_LOSS|UNKNOWN)(?=:|\\s|$)",
)
