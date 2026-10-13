package com.example.petu.core.ai.provider.local

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class LocalGenerationCancellationTest {
    @Test fun chunksAreAssembledOnceAndNativeFailureIsPreserved() = runBlocking {
        assertEquals("{\"value\":1}", awaitLocalGeneration(start = { text, done, _ ->
            text("{\"value\":"); text("1}"); done()
        }, cancel = { fail("Completed generation must not be cancelled") }))
        val failure = IllegalStateException("synthetic native failure")
        try {
            awaitLocalGeneration(start = { _, _, error -> error(failure) }, cancel = { fail() })
            fail()
        } catch (actual: Exception) { assertSame(failure, actual) }
    }

    @Test fun cancellationStopsNativeGenerationAndRetainsOwnershipUntilTerminalCallback() = runBlocking {
        lateinit var done: () -> Unit
        var stops = 0
        var closes = 0
        val job = async(start = CoroutineStart.UNDISPATCHED) {
            runLocalGeneration(generate = {
                awaitLocalGeneration(start = { _, terminal, _ -> done = terminal }, cancel = { stops++ })
            }, close = { failed -> assertTrue(failed); closes++ })
        }
        job.cancel()
        // Drive the cancelled continuation deterministically, without a deadline.
        kotlinx.coroutines.yield()
        assertEquals(1, stops)
        assertEquals(0, closes)
        assertFalse(job.isCompleted)
        done()
        job.join()
        assertTrue(job.isCancelled)
        assertEquals(1, closes)
    }

    @Test fun cancellationBeforeStartNeverCallsNativeAndLateSuccessIsNotPublished() = runBlocking {
        val before = async(start = CoroutineStart.LAZY) {
            awaitLocalGeneration(start = { _, _, _ -> fail("Cancelled before start") }, cancel = { fail() })
        }
        before.cancel(); before.join()
        lateinit var done: () -> Unit
        val late = async(start = CoroutineStart.UNDISPATCHED) {
            awaitLocalGeneration(start = { text, terminal, _ -> text("answer"); done = terminal }, cancel = { fail("Already terminal") })
        }
        done()
        late.cancel()
        try { late.await(); fail("Late success must not escape cancellation") } catch (_: CancellationException) { }
    }
}
