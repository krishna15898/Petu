package com.example.petu.feature.nutrition.domain.async

import androidx.work.Data
import androidx.work.ListenableWorker.Result
import androidx.work.WorkerParameters
import com.example.petu.core.integrations.fitbit.FitbitAuthRepository
import com.example.petu.core.ui.feedback.ActionFeedback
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
    private val feedback = mock<ActionFeedback>()
    private fun worker(attempt: Int, id: Long = 7): FitbitMealDeletionWorker {
        val params = mock<WorkerParameters>()
        whenever(params.id).thenReturn(UUID.randomUUID())
        whenever(params.inputData).thenReturn(Data.Builder().putLong(FitbitMealDeletionScheduler.KEY_LOG_ID, id).build())
        whenever(params.runAttemptCount).thenReturn(attempt)
        return FitbitMealDeletionWorker(RuntimeEnvironment.getApplication(), params, auth, feedback)
    }

    @Test fun threeRetriesThenOneFailureToastWithoutAnyLocalDatabaseDependency() = runTest {
        whenever(auth.getAccessToken()).thenReturn("synthetic-token")
        whenever(auth.deleteFoodLog(7)).thenReturn(kotlin.Result.failure(IllegalStateException("offline")))
        for (attempt in 0..2) assertEquals(Result.retry(), worker(attempt).doWork())
        verifyNoInteractions(feedback)
        assertEquals(Result.failure(), worker(3).doWork())
        verify(auth, times(4)).deleteFoodLog(7)
        verify(feedback).show(FitbitMealDeletionScheduler.FAILURE_MESSAGE)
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
        verify(feedback).show(FitbitMealDeletionScheduler.FAILURE_MESSAGE)
    }

    @Test fun hungRequestTimesOutAndEventuallyWarns() = runTest {
        whenever(auth.getAccessToken()).thenReturn("synthetic-token")
        doSuspendableAnswer { awaitCancellation() }.whenever(auth).deleteFoodLog(7)
        assertEquals(Result.retry(), worker(0).doWork())
        assertEquals(Result.failure(), worker(3).doWork())
        verify(feedback).show(FitbitMealDeletionScheduler.FAILURE_MESSAGE)
    }

    @Test fun cancellationIsNotRetriedOrReportedAsFailure() = runTest {
        whenever(auth.getAccessToken()).thenReturn("synthetic-token")
        whenever(auth.deleteFoodLog(7)).thenThrow(CancellationException("stopped"))
        try { worker(0).doWork(); fail("Expected cancellation") } catch (_: CancellationException) { }
        verifyNoInteractions(feedback)
    }

    @Test fun malformedWorkNeverCallsFitbit() = runTest {
        assertEquals(Result.failure(), worker(0, 0).doWork())
        verifyNoInteractions(auth, feedback)
    }

    @Test fun restartedWorkBeyondRetryLimitNeverSendsAnotherRequest() = runTest {
        assertEquals(Result.failure(), worker(4).doWork())
        verifyNoInteractions(auth)
        verify(feedback).show(FitbitMealDeletionScheduler.FAILURE_MESSAGE)
    }
}
