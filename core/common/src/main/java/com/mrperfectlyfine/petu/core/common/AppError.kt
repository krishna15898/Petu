package com.mrperfectlyfine.petu.core.common

sealed interface AppError {
    data class Network(val cause: Throwable?) : AppError
    data class Api(val status: Int, val message: String?, val reason: ApiFailureReason? = null) : AppError
    data class Parsing(val message: String?) : AppError
    sealed interface Llm : AppError {
        data object InvalidModelSelection : Llm
        data object LocalModelUnavailable : Llm
        data object IncompatibleLocalRuntime : Llm
        data object UnsupportedReasoningResponse : Llm
        data class UnsupportedCapability(val capability: String, val modelName: String) : Llm
        data class UnparseableOutput(val raw: String) : Llm
        /** Safe account guidance. retryable classifies user retry; it never authorizes automatic retry. */
        data class AccountAccess(val message: String, val retryable: Boolean = false) : Llm
        /** Stable diagnostics only: never include native exception messages or request data. */
        data class LocalExecutionFailure(
            val modelName: String,
            val stage: LocalExecutionStage,
            val status: LocalRuntimeStatus,
            val detail: LocalRuntimeDetail = LocalRuntimeDetail.UNKNOWN,
        ) : Llm
    }
    data class Unexpected(val cause: Throwable) : AppError
}

enum class LocalExecutionStage { PROVIDER, MODEL, REQUEST, GENERATION, CLEANUP }

/** Finite native failure categories; raw exception payloads never leave the adapter. */
enum class LocalRuntimeDetail { CONSTRAINT_COMMIT, CONSTRAINT_MASK, CONSTRAINT_SETUP, SCHEMA, TOKEN_LIMIT, TOKENIZER, UNKNOWN }

enum class LocalRuntimeStatus {
    CANCELLED, INVALID_ARGUMENT, DEADLINE_EXCEEDED, NOT_FOUND, ALREADY_EXISTS,
    PERMISSION_DENIED, UNAUTHENTICATED, RESOURCE_EXHAUSTED, FAILED_PRECONDITION,
    ABORTED, OUT_OF_RANGE, UNIMPLEMENTED, INTERNAL, UNAVAILABLE, DATA_LOSS, LINKAGE, UNKNOWN,
}

/** Safe categories for provider failures; never raw provider messages or request input. */
enum class ApiFailureReason {
    KEY_MISSING, KEY_EXPIRED, KEY_REJECTED, ACCESS_DENIED, QUOTA_EXHAUSTED,
    RATE_LIMITED, SERVER_BUSY, SERVER_UNAVAILABLE, TIMED_OUT, MODEL_UNAVAILABLE,
    REQUEST_REJECTED, CONTENT_BLOCKED,
}
