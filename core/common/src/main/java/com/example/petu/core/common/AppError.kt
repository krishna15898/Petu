package com.example.petu.core.common

sealed interface AppError {
    data class Network(val cause: Throwable?) : AppError
    data class Api(val status: Int, val message: String?) : AppError
    data class Parsing(val message: String?) : AppError
    sealed interface Llm : AppError {
        data object BlockedByPrivacyPolicy : Llm
        data object LocalModelUnavailable : Llm
        data class UnparseableOutput(val raw: String) : Llm
    }
    data class Unexpected(val cause: Throwable) : AppError
}
