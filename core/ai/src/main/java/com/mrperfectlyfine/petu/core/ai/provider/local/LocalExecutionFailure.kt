package com.mrperfectlyfine.petu.core.ai.provider.local

import com.mrperfectlyfine.petu.core.common.AppError
import com.mrperfectlyfine.petu.core.common.LocalExecutionStage
import com.mrperfectlyfine.petu.core.common.LocalRuntimeStatus
import com.mrperfectlyfine.petu.core.common.LocalRuntimeDetail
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
    var detail = LocalRuntimeDetail.UNKNOWN
    // SDKs can wrap a native status. Bound traversal even for cyclic cause chains.
    repeat(8) {
        val current = cause ?: return@repeat
        if (current is CancellationException) throw current
        if (current is VirtualMachineError) throw current
        if (current is LinkageError) {
            status = LocalRuntimeStatus.LINKAGE
            return AppError.Llm.LocalExecutionFailure(modelName, stage, status)
        }
        if (current.javaClass.name == SDK_EXCEPTION_CLASS && detail == LocalRuntimeDetail.UNKNOWN) {
            detail = nativeDetail(current.message.orEmpty())
        }
        if (status == LocalRuntimeStatus.UNKNOWN) {
            // Async LiteRT callbacks use an Abseil numeric code instead of the
            // synchronous status prefix. Only trust this envelope on the SDK type.
            if (current.javaClass.name == SDK_EXCEPTION_CLASS) {
                status = asyncNativeStatus(current.message.orEmpty())
            }
            val code = NATIVE_STATUS.find(current.message.orEmpty())?.groupValues?.get(1)
            status = LocalRuntimeStatus.entries.firstOrNull { it.name == code } ?: status
        }
        cause = current.cause
    }
    return AppError.Llm.LocalExecutionFailure(modelName, stage, status, detail)
}

internal fun nativeDetail(message: String): LocalRuntimeDetail = when {
    "Failed to commit token" in message || "self.parser.inference_caps.ff_tokens" in message -> LocalRuntimeDetail.CONSTRAINT_COMMIT
    "Failed to compute mask" in message || "compute_mask() called after stop" in message -> LocalRuntimeDetail.CONSTRAINT_MASK
    "ConstraintProvider only supports" in message || "Failed to create" in message && "constraint" in message.lowercase() -> LocalRuntimeDetail.CONSTRAINT_SETUP
    "Unsupported schema type" in message || "UnsatisfiableSchema" in message -> LocalRuntimeDetail.SCHEMA
    "maximum number of tokens" in message || "max tokens reached" in message.lowercase() -> LocalRuntimeDetail.TOKEN_LIMIT
    "Constrained decoding is only supported for SentencePiece tokenizer" in message -> LocalRuntimeDetail.TOKENIZER
    else -> LocalRuntimeDetail.UNKNOWN
}

private val ASYNC_STATUS = Regex("^Status Code: ([0-9]{1,2})\\. Message:")
private val NATIVE_CODES = mapOf(
    1 to LocalRuntimeStatus.CANCELLED, 2 to LocalRuntimeStatus.UNKNOWN,
    3 to LocalRuntimeStatus.INVALID_ARGUMENT, 4 to LocalRuntimeStatus.DEADLINE_EXCEEDED,
    5 to LocalRuntimeStatus.NOT_FOUND, 6 to LocalRuntimeStatus.ALREADY_EXISTS,
    7 to LocalRuntimeStatus.PERMISSION_DENIED, 8 to LocalRuntimeStatus.RESOURCE_EXHAUSTED,
    9 to LocalRuntimeStatus.FAILED_PRECONDITION, 10 to LocalRuntimeStatus.ABORTED,
    11 to LocalRuntimeStatus.OUT_OF_RANGE, 12 to LocalRuntimeStatus.UNIMPLEMENTED,
    13 to LocalRuntimeStatus.INTERNAL, 14 to LocalRuntimeStatus.UNAVAILABLE,
    15 to LocalRuntimeStatus.DATA_LOSS, 16 to LocalRuntimeStatus.UNAUTHENTICATED,
)

private val NATIVE_STATUS = Regex(
    "^(?:Failed to [^:\\r\\n]{1,80}:\\s*)?" +
        "(CANCELLED|INVALID_ARGUMENT|DEADLINE_EXCEEDED|NOT_FOUND|ALREADY_EXISTS|" +
        "PERMISSION_DENIED|UNAUTHENTICATED|RESOURCE_EXHAUSTED|FAILED_PRECONDITION|" +
        "ABORTED|OUT_OF_RANGE|UNIMPLEMENTED|INTERNAL|UNAVAILABLE|DATA_LOSS|UNKNOWN)(?=:|\\s|$)",
)

// Failure handling must also work when the native wrapper itself cannot be loaded.
// Its JNI-facing names are retained by the SDK consumer rules.
private const val SDK_EXCEPTION_CLASS = "com.google.ai.edge.litertlm.LiteRtLmJniException"

internal fun asyncNativeStatus(message: String): LocalRuntimeStatus {
    val numeric = ASYNC_STATUS.find(message)?.groupValues?.get(1)?.toIntOrNull()
    return NATIVE_CODES[numeric] ?: LocalRuntimeStatus.UNKNOWN
}
