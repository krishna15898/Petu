package com.example.petu.core.common

sealed interface AppError {
    data class Network(val cause: Throwable?) : AppError
    data class Api(val status: Int, val message: String?, val reason: ApiFailureReason? = null) : AppError
    data class Parsing(val message: String?) : AppError
    sealed interface Llm : AppError {
        data object InvalidModelSelection : Llm
        data object LocalModelUnavailable : Llm
        data class UnsupportedCapability(val capability: String, val modelName: String) : Llm
        data class UnparseableOutput(val raw: String) : Llm
        /** Safe account guidance. retryable classifies user retry; it never authorizes automatic retry. */
        data class AccountAccess(val message: String, val retryable: Boolean = false) : Llm
    }
    data class Unexpected(val cause: Throwable) : AppError
}

/** Safe categories for provider failures; never raw provider messages or request input. */
enum class ApiFailureReason {
    KEY_MISSING, KEY_EXPIRED, KEY_REJECTED, ACCESS_DENIED, QUOTA_EXHAUSTED,
    RATE_LIMITED, SERVER_BUSY, SERVER_UNAVAILABLE, TIMED_OUT, MODEL_UNAVAILABLE,
    REQUEST_REJECTED, CONTENT_BLOCKED,
}
