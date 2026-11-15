package com.mrperfectlyfine.petu.core.ai.provider

import com.mrperfectlyfine.petu.core.common.ApiFailureReason
import com.mrperfectlyfine.petu.core.common.AppError
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** Classify provider replies without carrying their payload into saved user-facing errors. */
internal fun aiHttpError(status: Int, body: String?): AppError.Api {
    val error = runCatching { Json.parseToJsonElement(body.orEmpty()) as? JsonObject }.getOrNull()
        ?.get("error")
    val fields = error as? JsonObject
    val details = (fields?.get("details") as? JsonArray).orEmpty().filterIsInstance<JsonObject>()
    val code = (listOf("code", "type", "status").mapNotNull { (fields?.get(it) as? JsonPrimitive)?.content } +
        details.mapNotNull { (it["reason"] as? JsonPrimitive)?.content })
        .joinToString(" ").lowercase()
    val message = (fields?.get("message") as? JsonPrimitive)?.content.orEmpty().lowercase()
    val detail = "$code $message"
    // Gemini uses the same RESOURCE_EXHAUSTED message for minute and daily limits.
    // Only structured daily violations or explicit billing errors establish exhaustion.
    val quotaIds = details.flatMap { (it["violations"] as? JsonArray).orEmpty() }
        .filterIsInstance<JsonObject>()
        .mapNotNull { (it["quotaId"] as? JsonPrimitive)?.content?.lowercase() }
    val dailyQuota = quotaIds.any { "perday" in it || "daily" in it }
    val reason = when {
        dailyQuota || listOf("insufficient_quota", "billing_hard_limit", "credit balance", "insufficient credit", "out of credit", "billing account").any { it in detail } -> ApiFailureReason.QUOTA_EXHAUSTED
        listOf("api_key_expired", "key has expired", "expired api key").any { it in detail } -> ApiFailureReason.KEY_EXPIRED
        // Restricted OpenAI keys can return 401 for missing endpoint scopes.
        // Preserve permission guidance instead of treating a valid key as revoked.
        listOf("insufficient_permissions", "permission_denied", "missing scopes", "insufficient permissions").any { it in detail } -> ApiFailureReason.ACCESS_DENIED
        listOf("invalid_api_key", "api_key_invalid", "authentication_error", "api key not valid", "incorrect api key").any { it in detail } || status == 401 -> ApiFailureReason.KEY_REJECTED
        listOf("model_not_found", "model not found", "model does not exist", "not a valid model", "model is not available").any { it in detail } || status == 404 -> ApiFailureReason.MODEL_UNAVAILABLE
        "content_filter" in code || "content_policy" in code -> ApiFailureReason.CONTENT_BLOCKED
        "overloaded" in detail || status == 529 || status == 503 -> ApiFailureReason.SERVER_BUSY
        status == 429 || "rate_limit" in code -> ApiFailureReason.RATE_LIMITED
        status == 403 -> ApiFailureReason.ACCESS_DENIED
        status == 408 || status == 504 -> ApiFailureReason.TIMED_OUT
        status in 500..599 -> ApiFailureReason.SERVER_UNAVAILABLE
        else -> ApiFailureReason.REQUEST_REJECTED
    }
    return AppError.Api(status, null, reason)
}

/** A broken error-body download must not hide the HTTP status that already failed. */
internal suspend fun HttpResponse.toAiError(): AppError.Api {
    val body = try {
        bodyAsText()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }
    return aiHttpError(status.value, body)
}

internal fun aiProviderException(error: Exception): AppError {
    if (error is CancellationException) throw error
    return if (error is SerializationException || error is io.ktor.serialization.ContentConvertException ||
        error is io.ktor.client.call.NoTransformationFoundException) {
        AppError.Parsing(null)
    } else {
        AppError.Network(error)
    }
}
