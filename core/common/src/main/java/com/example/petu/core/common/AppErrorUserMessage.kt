package com.example.petu.core.common

/** Converts infrastructure/provider failures into safe, short user-facing copy. */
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
        401, 403 -> "The selected AI service couldn't authenticate. Check Settings → AI Provider Keys and try again."
        408 -> "The request took too long. Please try again."
        429 -> "The AI service is busy right now. Please wait a moment and try again."
        500, 502, 503, 504 -> "The AI service is temporarily unavailable. Please try again shortly."
        else -> "The service couldn't complete that request. Please try again."
    }

    is AppError.Parsing -> "The AI returned an unexpected response. Please try again."
    AppError.Llm.InvalidModelSelection ->
        "The selected AI model is no longer available. Choose a model in Settings → AI Model Settings."
    AppError.Llm.LocalModelUnavailable ->
        "The selected on-device model isn't available here. Choose another model in Settings."
    is AppError.Llm.UnsupportedCapability ->
        "${modelName} doesn't support ${capability}. Choose a compatible model in Settings."
    is AppError.Llm.UnparseableOutput -> "The AI returned an unexpected response. Please try again."
    is AppError.Llm.AccountAccess -> message
    is AppError.Unexpected -> "Something went wrong. Please try again."
}
