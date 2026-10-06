package com.example.petu.core.common

sealed interface AppError {
    data class Network(val cause: Throwable?) : AppError
    data class Api(val status: Int, val message: String?) : AppError
    data class Parsing(val message: String?) : AppError
    sealed interface Llm : AppError {
        data object LocalModelUnavailable : Llm
        data class UnsupportedCapability(val capability: String, val modelName: String) : Llm
        data class UnparseableOutput(val raw: String) : Llm
        /** Safe, app-authored account/plan guidance; never raw provider output. */
        data class AccountAccess(val message: String, val retryable: Boolean = false) : Llm
    }
    data class Unexpected(val cause: Throwable) : AppError
}
