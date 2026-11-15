package com.mrperfectlyfine.petu.core.ai.provider.local

import com.mrperfectlyfine.petu.core.common.LocalExecutionStage
import com.mrperfectlyfine.petu.core.common.LocalRuntimeStatus
import com.mrperfectlyfine.petu.core.common.toUserMessage
import kotlinx.coroutines.CancellationException
import org.junit.Assert.*
import org.junit.Test

class LocalExecutionFailureTest {
    @Test fun asyncSdkCodesAreRetainedWithoutTrustingArbitraryExceptionMessages() {
        val envelope = "Status Code: 13. Message: synthetic-private-input"
        assertEquals(LocalRuntimeStatus.INTERNAL, asyncNativeStatus(envelope))
        assertEquals(LocalRuntimeStatus.UNKNOWN, localExecutionFailure("Synthetic model", LocalExecutionStage.GENERATION,
            IllegalStateException(envelope)).status)
    }
    @Test fun detailedSdkFaultsRemainFiniteAndNeverExposeTheirPayload() {
        val payload = "synthetic-private-meal-key-path"
        for ((marker, detail) in listOf(
            "Failed to commit token" to com.mrperfectlyfine.petu.core.common.LocalRuntimeDetail.CONSTRAINT_COMMIT,
            "compute_mask() called after stop" to com.mrperfectlyfine.petu.core.common.LocalRuntimeDetail.CONSTRAINT_MASK,
            "FstConstraintProvider only supports FstConstraintArg" to com.mrperfectlyfine.petu.core.common.LocalRuntimeDetail.CONSTRAINT_SETUP,
            "Unsupported schema type" to com.mrperfectlyfine.petu.core.common.LocalRuntimeDetail.SCHEMA,
            "maximum number of tokens" to com.mrperfectlyfine.petu.core.common.LocalRuntimeDetail.TOKEN_LIMIT,
            "Constrained decoding is only supported for SentencePiece tokenizer" to com.mrperfectlyfine.petu.core.common.LocalRuntimeDetail.TOKENIZER,
        )) {
            val recognized = nativeDetail("Failed to call nativeSendMessage: INTERNAL: $marker $payload")
            val failure = com.mrperfectlyfine.petu.core.common.AppError.Llm.LocalExecutionFailure(
                "Synthetic model", LocalExecutionStage.GENERATION, LocalRuntimeStatus.INTERNAL, recognized)
            assertEquals(detail, failure.detail)
            assertTrue(failure.toUserMessage().contains("INTERNAL_${detail.name}"))
            assertFalse(failure.toUserMessage().contains(payload))
            assertEquals(com.mrperfectlyfine.petu.core.common.LocalRuntimeDetail.UNKNOWN,
                localExecutionFailure("Synthetic model", LocalExecutionStage.GENERATION, IllegalStateException(marker)).detail)
        }
    }

    @Test fun nativeStatusAndStageSurviveWithoutLeakingExceptionPayloads() {
        val privatePayload = "synthetic-key-private-meal-and-model-path"
        for (stage in LocalExecutionStage.entries) {
            for (status in LocalRuntimeStatus.entries.filter { it !in setOf(LocalRuntimeStatus.LINKAGE, LocalRuntimeStatus.UNKNOWN) }) {
                val error = IllegalStateException("Failed to create conversation: ${status.name}: $privatePayload")
                val failure = localExecutionFailure("Gemma 4 E2B", stage, error)
                assertEquals(stage, failure.stage)
                assertEquals(status, failure.status)
                assertTrue(failure.toUserMessage().contains("LOCAL_${stage.name}_${status.name}"))
                assertFalse(failure.toUserMessage().contains(privatePayload))
            }
        }
    }

    @Test fun wrappedLinkageTakesPrecedenceAndArbitraryMessagesAreNotSdkStatuses() {
        val linkage = RuntimeException("INTERNAL: private body", UnsatisfiedLinkError("private library path"))
        assertEquals(LocalRuntimeStatus.LINKAGE, localExecutionFailure("Gemma", LocalExecutionStage.PROVIDER, linkage).status)
        val arbitrary = IllegalStateException("private input contains INVALID_ARGUMENT: more private input")
        assertEquals(LocalRuntimeStatus.UNKNOWN, localExecutionFailure("Gemma", LocalExecutionStage.MODEL, arbitrary).status)
        val wrapped = RuntimeException("wrapper", IllegalStateException("RESOURCE_EXHAUSTED: private body"))
        assertEquals(LocalRuntimeStatus.RESOURCE_EXHAUSTED, localExecutionFailure("Gemma", LocalExecutionStage.MODEL, wrapped).status)
    }

    @Test fun cancellationAndVmFailuresAreNotConvertedIntoAiFailures() {
        val cancelled = CancellationException("private cancellation")
        val vm = OutOfMemoryError("synthetic VM failure")
        for ((error, expected) in listOf(cancelled to cancelled, RuntimeException("wrapper", cancelled) to cancelled, vm to vm)) {
            try {
                localExecutionFailure("Gemma", LocalExecutionStage.GENERATION, error)
                fail("Must preserve cancellation/VM failure")
            } catch (actual: Throwable) { assertSame(expected, actual) }
        }
    }

    @Test fun cleanupDoesNotReplaceTheGenerationFailureOrCancellation() {
        for (primary in listOf(IllegalStateException("generation"), UnsatisfiedLinkError("native linkage"), CancellationException("cancelled"), OutOfMemoryError("synthetic VM failure"))) {
            var attempts = 0
            var closes = 0
            val cleanup = IllegalStateException("cleanup")
            try {
                runLocalGeneration(generate = { attempts++; throw primary }, close = { failed ->
                    assertTrue(failed); closes++; throw cleanup
                })
                fail("Must report original failure")
            } catch (actual: Throwable) {
                assertSame(primary, actual)
                assertArrayEquals(arrayOf(cleanup), actual.suppressed)
            }
            assertEquals(1, attempts)
            assertEquals(1, closes)
        }
    }

    @Test fun successClosesOnceAndCleanupFailurePreventsPublishingAResult() {
        var closes = 0
        assertEquals("answer", runLocalGeneration(generate = { "answer" }, close = { failed -> assertFalse(failed); closes++ }))
        assertEquals(1, closes)
        val error = IllegalStateException("cleanup failure")
        try {
            runLocalGeneration(generate = { "answer" }, close = { failed -> assertFalse(failed); throw error })
            fail("Cleanup failure must prevent success")
        } catch (actual: Exception) { assertSame(error, actual) }
    }
}
