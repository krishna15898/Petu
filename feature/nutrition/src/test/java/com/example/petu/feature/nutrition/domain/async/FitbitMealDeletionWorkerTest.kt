package com.example.petu.feature.nutrition.domain.async

import androidx.work.Data
import androidx.work.ListenableWorker.Result
import androidx.work.WorkerParameters
import com.example.petu.core.integrations.fitbit.FitbitAuthRepository
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class FitbitMealDeletionWorkerTest {
    private val auth = mock<FitbitAuthRepository>()
    private val feedback = mock<FitbitCleanupFeedback>()
    private val meals = mock<com.example.petu.feature.nutrition.data.db.LoggedMealDao>()
    private fun worker(attempt: Int, id: Long = 7, durable: Boolean = false): FitbitMealDeletionWorker {
        val params = mock<WorkerParameters>()
        whenever(params.id).thenReturn(UUID.randomUUID())
        whenever(params.inputData).thenReturn(Data.Builder().putLong(FitbitMealDeletionScheduler.KEY_LOG_ID, id).putBoolean(FitbitMealDeletionScheduler.KEY_OUTBOX, durable).build())
        whenever(params.runAttemptCount).thenReturn(attempt)
        return FitbitMealDeletionWorker(RuntimeEnvironment.getApplication(), params, auth, feedback, meals)
    }

    @Test fun legacyWorkKeepsThreeRetriesAndOneFailureToast() = runTest {
        whenever(auth.getAccessToken()).thenReturn("synthetic-token")
        whenever(auth.deleteFoodLog(7)).thenReturn(kotlin.Result.failure(IllegalStateException("offline")))
        for (attempt in 0..2) assertEquals(Result.retry(), worker(attempt).doWork())
        verifyNoInteractions(feedback)
        assertEquals(Result.failure(), worker(3).doWork())
        verify(auth, times(4)).deleteFoodLog(7)
        verify(feedback).record(7)
    }

    @Test fun successOnRetryStopsWithoutWarning() = runTest {
        whenever(auth.getAccessToken()).thenReturn("synthetic-token")
        whenever(auth.deleteFoodLog(7)).thenReturn(kotlin.Result.failure(IllegalStateException("offline")), kotlin.Result.success(Unit))
        assertEquals(Result.retry(), worker(0).doWork())
        assertEquals(Result.success(), worker(1).doWork())
        verify(auth, times(2)).deleteFoodLog(7)
        verifyNoInteractions(feedback)
    }

    @Test fun disconnectedFitbitStillExhaustsBoundedCleanupWithoutApiCalls() = runTest {
        whenever(auth.getAccessToken()).thenReturn(null)
        for (attempt in 0..2) assertEquals(Result.retry(), worker(attempt).doWork())
        assertEquals(Result.failure(), worker(3).doWork())
        verify(auth, never()).deleteFoodLog(any())
        verify(feedback).record(7)
    }

    @Test fun hungRequestTimesOutAndEventuallyWarns() = runTest {
        whenever(auth.getAccessToken()).thenReturn("synthetic-token")
        doSuspendableAnswer { awaitCancellation() }.whenever(auth).deleteFoodLog(7)
        assertEquals(Result.retry(), worker(0).doWork())
        assertEquals(Result.failure(), worker(3).doWork())
        verify(feedback).record(7)
    }

    @Test fun cancellationIsNotRetriedOrReportedAsFailure() = runTest {
        whenever(auth.getAccessToken()).thenReturn("synthetic-token")
        whenever(auth.deleteFoodLog(7)).thenThrow(CancellationException("stopped"))
        try { worker(0).doWork(); fail("Expected cancellation") } catch (_: CancellationException) { }
        verifyNoInteractions(feedback)
    }


    @Test fun missingRetiredOutboxNeverSendsOrWarnsAgain() = runTest {
        whenever(meals.fitbitDeletionAttempts(7)).thenReturn(null)
        assertEquals(Result.success(), worker(0, durable = true).doWork())
        verifyNoInteractions(auth, feedback)
    }

    @Test fun durableAttemptBudgetSurvivesFreshWorkRequestsAfterRestart() = runTest {
        var attempts = 0
        var present = true
        whenever(meals.fitbitDeletionAttempts(7)).thenAnswer { if (present) attempts else null }
        whenever(meals.claimFitbitDeletionAttempt(7)).thenAnswer { if (present && attempts < 4) { attempts++; 1 } else 0 }
        doSuspendableAnswer { present = false; Unit }.whenever(meals).retireFitbitDeletion(7)
        whenever(auth.getAccessToken()).thenReturn("synthetic-token")
        whenever(auth.deleteFoodLog(7)).thenReturn(kotlin.Result.failure(IllegalStateException("offline")))
        repeat(3) { assertEquals(Result.retry(), worker(0, durable = true).doWork()) }
        assertEquals(Result.failure(), worker(0, durable = true).doWork())
        assertEquals(Result.success(), worker(0, durable = true).doWork())
        verify(auth, times(4)).deleteFoodLog(7)
        verify(feedback, times(1)).record(7)
    }

    @Test fun successfulDurableWorkRetiresBeforeCommittingResult() = runTest {
        whenever(meals.fitbitDeletionAttempts(7)).thenReturn(0)
        whenever(meals.claimFitbitDeletionAttempt(7)).thenReturn(1)
        whenever(auth.getAccessToken()).thenReturn("synthetic-token")
        whenever(auth.deleteFoodLog(7)).thenReturn(kotlin.Result.success(Unit))
        assertEquals(Result.success(), worker(0, durable = true).doWork())
        inOrder(meals, auth) {
            verify(meals).claimFitbitDeletionAttempt(7)
            verify(auth).deleteFoodLog(7)
            verify(meals).retireFitbitDeletion(7)
        }
        verifyNoInteractions(feedback)
    }

    @Test fun crashAfterLastClaimCannotSendAFifthRequest() = runTest {
        whenever(meals.fitbitDeletionAttempts(7)).thenReturn(4)
        whenever(meals.claimFitbitDeletionAttempt(7)).thenReturn(0)
        assertEquals(Result.failure(), worker(0, durable = true).doWork())
        verifyNoInteractions(auth)
        inOrder(feedback, meals) {
            verify(feedback).record(7)
            verify(meals).retireFitbitDeletion(7)
        }
    }

    @Test fun failedReceiptWriteKeepsTheLastDurableHandleWithoutSendingAgain() = runTest {
        whenever(meals.fitbitDeletionAttempts(7)).thenReturn(4)
        whenever(meals.claimFitbitDeletionAttempt(7)).thenReturn(0)
        doSuspendableAnswer { throw java.io.IOException("synthetic full storage") }.whenever(feedback).record(7)
        try { worker(0, durable = true).doWork(); fail("Expected persistence failure") }
        catch (_: java.io.IOException) { }
        verify(meals, never()).retireFitbitDeletion(7)
        verifyNoInteractions(auth)
    }

    @Test fun malformedWorkNeverCallsFitbit() = runTest {
        assertEquals(Result.failure(), worker(0, 0).doWork())
        verifyNoInteractions(auth, feedback)
    }

    @Test fun restartedWorkBeyondRetryLimitNeverSendsAnotherRequest() = runTest {
        assertEquals(Result.failure(), worker(4).doWork())
        verifyNoInteractions(auth)
        verify(feedback).record(7)
    }
}
