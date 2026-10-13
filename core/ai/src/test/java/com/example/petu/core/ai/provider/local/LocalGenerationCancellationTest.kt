package com.example.petu.core.ai.provider.local

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class LocalGenerationCancellationTest {
    @Test fun synchronousReturnAndNativeFailureArePreservedWithoutCallbacks() = runBlocking {
        assertEquals("{\"value\":1}", awaitLocalGeneration(generate = { "{\"value\":1}" }, cancel = { fail() }))
        val failure = IllegalStateException("synthetic native failure")
        try {
            awaitLocalGeneration(generate = { throw failure }, cancel = { fail() })
            fail()
        } catch (actual: Exception) { assertTrue(generateSequence(actual as Throwable) { it.cause }.any { it === failure }) }
    }

    @Test fun cancellationStopsBlockedNativeCallAndRetainsOwnershipUntilReturn() = runBlocking {
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val stops = AtomicInteger()
        val closes = AtomicInteger()
        val job = async(Dispatchers.IO) {
            runLocalGeneration(generate = {
                awaitLocalGeneration(generate = {
                    entered.countDown()
                    check(release.await(5, TimeUnit.SECONDS))
                    "late success"
                }, cancel = { stops.incrementAndGet() })
            }, close = { failed -> assertTrue(failed); closes.incrementAndGet() })
        }
        assertTrue(entered.await(5, TimeUnit.SECONDS))
        job.cancel()
        assertEquals(1, stops.get())
        assertEquals(0, closes.get())
        assertFalse(job.isCompleted)
        release.countDown()
        withTimeout(5_000) { job.join() }
        assertTrue(job.isCancelled)
        assertEquals(1, closes.get())
    }

    @Test fun cancellationBeforeStartNeverCallsNative() = runBlocking {
        val before = async(start = CoroutineStart.LAZY) {
            awaitLocalGeneration(generate = { fail("Cancelled before start"); "" }, cancel = { fail() })
        }
        before.cancel(); before.join()
    }

    @Test fun lateNativeFailureAndCancellationFailureDoNotEscapeDeletion() = runBlocking {
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val failure = IllegalStateException("late native failure")
        val cancelFailure = IllegalStateException("cancel failure")
        val closes = AtomicInteger()
        val job = async(Dispatchers.IO) {
            runLocalGeneration(generate = {
                awaitLocalGeneration(generate = {
                    entered.countDown()
                    check(release.await(5, TimeUnit.SECONDS))
                    throw failure
                }, cancel = { throw cancelFailure })
            }, close = { failed -> assertTrue(failed); closes.incrementAndGet() })
        }
        assertTrue(entered.await(5, TimeUnit.SECONDS)); job.cancel()
        assertEquals(0, closes.get()); release.countDown()
        try { withTimeout(5_000) { job.await() }; fail() } catch (cancelled: CancellationException) {
            assertTrue(generateSequence(cancelled as Throwable) { it.cause }
                .any { it.suppressed.contains(cancelFailure) })
        }
        assertEquals(1, closes.get())
    }
}
