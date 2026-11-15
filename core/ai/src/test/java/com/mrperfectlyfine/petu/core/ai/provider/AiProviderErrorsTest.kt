package com.mrperfectlyfine.petu.core.ai.provider

import com.mrperfectlyfine.petu.core.common.ApiFailureReason
import com.mrperfectlyfine.petu.core.common.AppError
import com.mrperfectlyfine.petu.core.common.toUserMessage
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import org.junit.Assert.*
import org.junit.Test

class AiProviderErrorsTest {
    @Test fun creditExhaustionDiffersFromRateLimitsAndOverload() {
        assertEquals(ApiFailureReason.QUOTA_EXHAUSTED, aiHttpError(429,
            """{"error":{"code":"insufficient_quota","message":"private account details"}}""").reason)
        assertEquals(ApiFailureReason.QUOTA_EXHAUSTED, aiHttpError(400,
            """{"error":{"type":"invalid_request_error","message":"Your credit balance is too low"}}""").reason)
        assertEquals(ApiFailureReason.RATE_LIMITED, aiHttpError(429,
            """{"error":{"status":"RESOURCE_EXHAUSTED","message":"You exceeded your current quota"}}""").reason)
        assertEquals(ApiFailureReason.RATE_LIMITED, aiHttpError(429,
            """{"error":{"code":"rate_limit_exceeded"}}""").reason)
        assertEquals(ApiFailureReason.SERVER_BUSY, aiHttpError(529, "<html>overloaded</html>").reason)
        assertEquals(ApiFailureReason.SERVER_UNAVAILABLE, aiHttpError(502, "<html>bad gateway</html>").reason)
    }

    @Test fun geminiStructuredQuotaViolationsDistinguishDailyAndMinuteLimits() {
        fun quota(id: String) = """{"error":{"status":"RESOURCE_EXHAUSTED","message":"You exceeded your current quota","details":[{"@type":"type.googleapis.com/google.rpc.QuotaFailure","violations":[{"quotaId":"$id"}]}]}}"""
        assertEquals(ApiFailureReason.RATE_LIMITED, aiHttpError(429, quota("GenerateRequestsPerMinutePerProjectPerModel")).reason)
        assertEquals(ApiFailureReason.QUOTA_EXHAUSTED, aiHttpError(429, quota("GenerateRequestsPerDayPerProjectPerModel-FreeTier")).reason)
        assertEquals(ApiFailureReason.KEY_EXPIRED, aiHttpError(400,
            """{"error":{"status":"INVALID_ARGUMENT","details":[{"@type":"type.googleapis.com/google.rpc.ErrorInfo","reason":"API_KEY_EXPIRED"}]}}""").reason)
    }

    @Test fun expiredMissingRejectedAndForbiddenKeysHaveDifferentGuidance() {
        assertEquals(ApiFailureReason.KEY_EXPIRED, aiHttpError(400,
            """{"error":{"status":"INVALID_ARGUMENT","message":"API key has expired"}}""").reason)
        assertEquals(ApiFailureReason.KEY_REJECTED, aiHttpError(400,
            """{"error":{"message":"API key not valid"}}""").reason)
        assertEquals(ApiFailureReason.KEY_REJECTED, aiHttpError(401, "unauthorized").reason)
        assertEquals(ApiFailureReason.ACCESS_DENIED, aiHttpError(403, null).reason)
        val restricted = aiHttpError(401,
            """{"error":{"type":"invalid_request_error","message":"Insufficient permissions. Missing scopes: api.responses.write. synthetic-private-key"}}""")
        assertEquals(ApiFailureReason.ACCESS_DENIED, restricted.reason)
        assertNull(restricted.message)
        assertFalse(restricted.toUserMessage().contains("synthetic-private-key"))
        assertTrue(AppError.Api(401, null, ApiFailureReason.KEY_MISSING).toUserMessage().contains("No API key"))
    }

    @Test fun unavailableModelsTimeoutAndMalformedResponsesAreSpecific() {
        assertEquals(ApiFailureReason.MODEL_UNAVAILABLE, aiHttpError(404, null).reason)
        assertEquals(ApiFailureReason.MODEL_UNAVAILABLE, aiHttpError(400,
            """{"error":{"code":"model_not_found"}}""").reason)
        assertEquals(ApiFailureReason.TIMED_OUT, aiHttpError(504, null).reason)
        assertTrue(aiProviderException(SerializationException("private response")) is AppError.Parsing)
        assertTrue(AppError.Parsing("private response").toUserMessage().contains("incomplete"))
    }

    @Test fun safeCopyNeverIncludesProviderPayloadsOrRawOutput() {
        val secret = "synthetic-key-and-private-input"
        val error = aiHttpError(401, """{"error":{"message":"$secret"}}""")
        assertNull(error.message)
        assertFalse(error.toUserMessage().contains(secret))
        assertFalse(AppError.Llm.UnparseableOutput(secret).toUserMessage().contains(secret))
        val guidance = ApiFailureReason.entries.map { AppError.Api(0, secret, it).toUserMessage() }
        assertEquals(guidance.size, guidance.toSet().size)
        assertTrue(guidance.none { secret in it })
    }

    @Test fun cancellationIsNotReportedAsAnAnalysisFailure() {
        val cancelled = CancellationException("stop analysis")
        try { aiProviderException(cancelled); fail("Cancellation must propagate") }
        catch (actual: CancellationException) { assertSame(cancelled, actual) }
    }
}
