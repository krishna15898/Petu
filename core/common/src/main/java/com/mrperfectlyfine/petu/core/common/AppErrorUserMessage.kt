package com.mrperfectlyfine.petu.core.common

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

    is AppError.Api -> when (reason) {
        ApiFailureReason.KEY_MISSING -> "No API key is configured for this AI provider. Add one in Settings → AI Provider Keys."
        ApiFailureReason.KEY_EXPIRED -> "The AI provider reports that your API key has expired. Update it in Settings → AI Provider Keys."
        ApiFailureReason.KEY_REJECTED -> "The AI provider rejected your API key. Check Settings → AI Provider Keys."
        ApiFailureReason.ACCESS_DENIED -> "Your API key does not have access to this model. Check provider permissions or choose another model."
        ApiFailureReason.QUOTA_EXHAUSTED -> "Your AI provider's credits or quota are exhausted. Check billing and usage limits before retrying."
        ApiFailureReason.RATE_LIMITED -> "The AI provider's request limit was reached. Wait before retrying."
        ApiFailureReason.SERVER_BUSY -> "The AI server is busy. Try again shortly."
        ApiFailureReason.SERVER_UNAVAILABLE -> "The AI service is temporarily unavailable. Try again shortly."
        ApiFailureReason.TIMED_OUT -> "The AI request timed out. Please try again."
        ApiFailureReason.MODEL_UNAVAILABLE -> "The AI provider cannot use the selected model. Choose another model in Settings → AI Model Settings."
        ApiFailureReason.REQUEST_REJECTED -> "The AI provider rejected the request. Check the selected model and input before retrying."
        ApiFailureReason.CONTENT_BLOCKED -> "The AI provider declined to analyze this input. Try a different description or photo."
        null -> when (status) {
            401, 403 -> "The selected AI service couldn't authenticate. Check Settings → AI Provider Keys and try again."
            408 -> "The request took too long. Please try again."
            429 -> "The AI service is busy right now. Please wait a moment and try again."
            500, 502, 503, 504 -> "The AI service is temporarily unavailable. Please try again shortly."
            else -> "The service couldn't complete that request. Please try again."
        }
    }

    is AppError.Parsing -> "The AI returned an invalid or incomplete response. Please try again."
    AppError.Llm.InvalidModelSelection ->
        "The selected AI model is no longer available. Choose a model in Settings → AI Model Settings."
    AppError.Llm.LocalModelUnavailable ->
        "The selected on-device model isn't ready. Check its download in Settings → AI Model Settings, then try again."
    AppError.Llm.IncompatibleLocalRuntime ->
        "Incompatible with 32-bit devices. Local AI requires a 64-bit app and device. Choose an online model in Settings → AI Model Settings."
    AppError.Llm.UnsupportedReasoningResponse ->
        "Claude returned reasoning blocks that Petu couldn't read. Tap Retry to try again. If this repeats, choose another model in Settings → AI Model Settings."
    is AppError.Llm.UnsupportedCapability ->
        "${modelName} doesn't support ${capability}. Choose a compatible model in Settings."
    is AppError.Llm.UnparseableOutput -> "The AI returned an invalid or incomplete response. Please try again."
    is AppError.Llm.AccountAccess -> message
    is AppError.Llm.LocalExecutionFailure -> {
        val failure = when (stage) {
            LocalExecutionStage.PROVIDER -> "The on-device AI runtime couldn't start."
            LocalExecutionStage.MODEL -> "$modelName couldn't load on this device."
            LocalExecutionStage.REQUEST -> "$modelName couldn't prepare this request."
            LocalExecutionStage.GENERATION -> "$modelName couldn't generate a response."
            LocalExecutionStage.CLEANUP -> "$modelName couldn't finish this request."
        }
        val suffix = if (detail == LocalRuntimeDetail.UNKNOWN) "" else "_${detail.name}"
        "$failure Your input was kept. Diagnostic: LOCAL_${stage.name}_${status.name}$suffix."
    }
    is AppError.Unexpected -> "Something went wrong. Please try again."
}
