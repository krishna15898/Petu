package com.example.petu.core.common

/**
 * Converts infrastructure/provider failures into short copy that is safe to show in the UI.
 * Raw exception text and provider JSON are deliberately kept out of user-facing screens.
 */
fun AppError.toUserMessage(): String = when (this) {
    is AppError.Network -> {
        val detail = buildString {
            append(cause?.javaClass?.simpleName.orEmpty())
            append(' ')
            append(cause?.message.orEmpty())
        }.lowercase()
        if ("timeout" in detail || "timed out" in detail) {
            "The request took too long. Please try again."
        } else {
            "Couldn't reach the service. Check your connection and try again."
        }
    }

    is AppError.Api -> when (status) {
        401, 403 -> "The AI service needs attention. Check its API key in Settings."
        408 -> "The request took too long. Please try again."
        429 -> "The AI service is busy right now. Please wait a moment and try again."
        500, 502, 503, 504 -> "The AI service is temporarily unavailable. Please try again shortly."
        else -> "The service couldn't complete that request. Please try again."
    }

    is AppError.Parsing -> "The AI returned an unexpected response. Please try again."
    AppError.Llm.LocalModelUnavailable ->
        "The selected on-device model isn't available here. Choose another model in Settings."
    is AppError.Llm.UnparseableOutput -> "The AI returned an unexpected response. Please try again."
    is AppError.Unexpected -> "Something went wrong. Please try again."
}
