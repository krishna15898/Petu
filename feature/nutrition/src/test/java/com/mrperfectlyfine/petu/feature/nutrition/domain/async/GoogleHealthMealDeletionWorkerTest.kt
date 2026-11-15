package com.mrperfectlyfine.petu.feature.nutrition.domain.async

import androidx.work.Data
import androidx.work.ListenableWorker.Result
import androidx.work.WorkerParameters
import com.mrperfectlyfine.petu.core.integrations.googlehealth.GoogleHealthAuthRepository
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
class GoogleHealthMealDeletionWorkerTest {
    @Test fun disabledReleaseLeavesDurableAndLegacyDeletionStateUntouched() = runTest {
        whenever(auth.isSyncDisabled).thenReturn(true)
        for (durable in listOf(false, true)) {
            assertEquals(Result.success(), worker(0, durable = durable).doWork())
        }
        verify(auth, never()).getAccessToken()
        verify(auth, never()).deleteFoodLog(any())
        verifyNoInteractions(meals, feedback)
    }
    private val auth = mock<GoogleHealthAuthRepository>()
    private val feedback = mock<GoogleHealthCleanupFeedback>()
    private val meals = mock<com.mrperfectlyfine.petu.feature.nutrition.data.db.LoggedMealDao>()
    private fun worker(attempt: Int, id: String = "users/test-user/dataTypes/nutrition-log/dataPoints/7", durable: Boolean = false): GoogleHealthMealDeletionWorker {
        val params = mock<WorkerParameters>()
        whenever(params.id).thenReturn(UUID.randomUUID())
        whenever(params.inputData).thenReturn(Data.Builder().putString(GoogleHealthMealDeletionScheduler.KEY_LOG_ID, id).putBoolean(GoogleHealthMealDeletionScheduler.KEY_OUTBOX, durable).build())
        whenever(params.runAttemptCount).thenReturn(attempt)
        return GoogleHealthMealDeletionWorker(RuntimeEnvironment.getApplication(), params, auth, feedback, meals)
    }

    @Test fun legacyWorkKeepsThreeRetriesAndOneFailureToast() = runTest {
        whenever(auth.getAccessToken()).thenReturn("synthetic-token"); whenever(auth.observeLinked()).thenReturn(kotlinx.coroutines.flow.flowOf(true)); whenever(auth.observeUserId()).thenReturn(kotlinx.coroutines.flow.flowOf("test-user"))
        whenever(auth.deleteFoodLog("users/test-user/dataTypes/nutrition-log/dataPoints/7")).thenReturn(kotlin.Result.failure(IllegalStateException("offline")))
        for (attempt in 0..2) assertEquals(Result.retry(), worker(attempt).doWork())
        verifyNoInteractions(feedback)
        assertEquals(Result.failure(), worker(3).doWork())
        verify(auth, times(4)).deleteFoodLog("users/test-user/dataTypes/nutrition-log/dataPoints/7")
        verify(feedback).record("users/test-user/dataTypes/nutrition-log/dataPoints/7")
    }

    @Test fun successOnRetryStopsWithoutWarning() = runTest {
        whenever(auth.getAccessToken()).thenReturn("synthetic-token"); whenever(auth.observeLinked()).thenReturn(kotlinx.coroutines.flow.flowOf(true)); whenever(auth.observeUserId()).thenReturn(kotlinx.coroutines.flow.flowOf("test-user"))
        whenever(auth.deleteFoodLog("users/test-user/dataTypes/nutrition-log/dataPoints/7")).thenReturn(kotlin.Result.failure(IllegalStateException("offline")), kotlin.Result.success(Unit))
        assertEquals(Result.retry(), worker(0).doWork())
        assertEquals(Result.success(), worker(1).doWork())
        verify(auth, times(2)).deleteFoodLog("users/test-user/dataTypes/nutrition-log/dataPoints/7")
        verifyNoInteractions(feedback)
    }

    @Test fun disconnectedGoogleHealthStillExhaustsBoundedCleanupWithoutApiCalls() = runTest {
        whenever(auth.getAccessToken()).thenReturn(null); whenever(auth.observeLinked()).thenReturn(kotlinx.coroutines.flow.flowOf(false)); whenever(auth.observeUserId()).thenReturn(kotlinx.coroutines.flow.flowOf(null))
        for (attempt in 0..2) assertEquals(Result.retry(), worker(attempt).doWork())
        assertEquals(Result.failure(), worker(3).doWork())
        verify(auth, never()).deleteFoodLog(any())
        verify(feedback).record("users/test-user/dataTypes/nutrition-log/dataPoints/7")
    }

    @Test fun hungRequestTimesOutAndEventuallyWarns() = runTest {
        whenever(auth.getAccessToken()).thenReturn("synthetic-token"); whenever(auth.observeLinked()).thenReturn(kotlinx.coroutines.flow.flowOf(true)); whenever(auth.observeUserId()).thenReturn(kotlinx.coroutines.flow.flowOf("test-user"))
        doSuspendableAnswer { awaitCancellation() }.whenever(auth).deleteFoodLog("users/test-user/dataTypes/nutrition-log/dataPoints/7")
        assertEquals(Result.retry(), worker(0).doWork())
        assertEquals(Result.failure(), worker(3).doWork())
        verify(feedback).record("users/test-user/dataTypes/nutrition-log/dataPoints/7")
    }

    @Test fun cancellationIsNotRetriedOrReportedAsFailure() = runTest {
        whenever(auth.getAccessToken()).thenReturn("synthetic-token"); whenever(auth.observeLinked()).thenReturn(kotlinx.coroutines.flow.flowOf(true)); whenever(auth.observeUserId()).thenReturn(kotlinx.coroutines.flow.flowOf("test-user"))
        whenever(auth.deleteFoodLog("users/test-user/dataTypes/nutrition-log/dataPoints/7")).thenThrow(CancellationException("stopped"))
        try { worker(0).doWork(); fail("Expected cancellation") } catch (_: CancellationException) { }
        verifyNoInteractions(feedback)
    }


    @Test fun missingRetiredOutboxNeverSendsOrWarnsAgain() = runTest {
        whenever(meals.fitbitDeletionAttempts("users/test-user/dataTypes/nutrition-log/dataPoints/7")).thenReturn(null)
        assertEquals(Result.success(), worker(0, durable = true).doWork())
        verify(auth, never()).getAccessToken()
        verify(auth, never()).deleteFoodLog(any())
        verifyNoInteractions(feedback)
    }

    @Test fun durableAttemptBudgetSurvivesFreshWorkRequestsAfterRestart() = runTest {
        var attempts = 0
        var present = true
        whenever(meals.fitbitDeletionAttempts("users/test-user/dataTypes/nutrition-log/dataPoints/7")).thenAnswer { if (present) attempts else null }
        whenever(meals.claimGoogleHealthDeletionAttempt("users/test-user/dataTypes/nutrition-log/dataPoints/7")).thenAnswer { if (present && attempts < 4) { attempts++; 1 } else 0 }
        doSuspendableAnswer { present = false; Unit }.whenever(meals).retireGoogleHealthDeletion("users/test-user/dataTypes/nutrition-log/dataPoints/7")
        whenever(auth.getAccessToken()).thenReturn("synthetic-token"); whenever(auth.observeLinked()).thenReturn(kotlinx.coroutines.flow.flowOf(true)); whenever(auth.observeUserId()).thenReturn(kotlinx.coroutines.flow.flowOf("test-user"))
        whenever(auth.deleteFoodLog("users/test-user/dataTypes/nutrition-log/dataPoints/7")).thenReturn(kotlin.Result.failure(IllegalStateException("offline")))
        repeat(3) { assertEquals(Result.retry(), worker(0, durable = true).doWork()) }
        assertEquals(Result.failure(), worker(0, durable = true).doWork())
        assertEquals(Result.success(), worker(0, durable = true).doWork())
        verify(auth, times(4)).deleteFoodLog("users/test-user/dataTypes/nutrition-log/dataPoints/7")
        verify(feedback, times(1)).record("users/test-user/dataTypes/nutrition-log/dataPoints/7")
    }

    @Test fun successfulDurableWorkRetiresBeforeCommittingResult() = runTest {
        whenever(meals.fitbitDeletionAttempts("users/test-user/dataTypes/nutrition-log/dataPoints/7")).thenReturn(0)
        whenever(meals.claimGoogleHealthDeletionAttempt("users/test-user/dataTypes/nutrition-log/dataPoints/7")).thenReturn(1)
        whenever(auth.getAccessToken()).thenReturn("synthetic-token"); whenever(auth.observeLinked()).thenReturn(kotlinx.coroutines.flow.flowOf(true)); whenever(auth.observeUserId()).thenReturn(kotlinx.coroutines.flow.flowOf("test-user"))
        whenever(auth.deleteFoodLog("users/test-user/dataTypes/nutrition-log/dataPoints/7")).thenReturn(kotlin.Result.success(Unit))
        assertEquals(Result.success(), worker(0, durable = true).doWork())
        inOrder(meals, auth) {
            verify(meals).claimGoogleHealthDeletionAttempt("users/test-user/dataTypes/nutrition-log/dataPoints/7")
            verify(auth).deleteFoodLog("users/test-user/dataTypes/nutrition-log/dataPoints/7")
            verify(meals).retireGoogleHealthDeletion("users/test-user/dataTypes/nutrition-log/dataPoints/7")
        }
        verifyNoInteractions(feedback)
    }

    @Test fun crashAfterLastClaimCannotSendAFifthRequest() = runTest {
        whenever(meals.fitbitDeletionAttempts("users/test-user/dataTypes/nutrition-log/dataPoints/7")).thenReturn(4)
        whenever(meals.claimGoogleHealthDeletionAttempt("users/test-user/dataTypes/nutrition-log/dataPoints/7")).thenReturn(0)
        assertEquals(Result.failure(), worker(0, durable = true).doWork())
        verify(auth, never()).getAccessToken(); verify(auth, never()).deleteFoodLog(any())
        inOrder(feedback, meals) {
            verify(feedback).record("users/test-user/dataTypes/nutrition-log/dataPoints/7")
            verify(meals).retireGoogleHealthDeletion("users/test-user/dataTypes/nutrition-log/dataPoints/7")
        }
    }

    @Test fun failedReceiptWriteKeepsTheLastDurableHandleWithoutSendingAgain() = runTest {
        whenever(meals.fitbitDeletionAttempts("users/test-user/dataTypes/nutrition-log/dataPoints/7")).thenReturn(4)
        whenever(meals.claimGoogleHealthDeletionAttempt("users/test-user/dataTypes/nutrition-log/dataPoints/7")).thenReturn(0)
        doSuspendableAnswer { throw java.io.IOException("synthetic full storage") }.whenever(feedback).record("users/test-user/dataTypes/nutrition-log/dataPoints/7")
        try { worker(0, durable = true).doWork(); fail("Expected persistence failure") }
        catch (_: java.io.IOException) { }
        verify(meals, never()).retireGoogleHealthDeletion("users/test-user/dataTypes/nutrition-log/dataPoints/7")
        verify(auth, never()).getAccessToken(); verify(auth, never()).deleteFoodLog(any())
    }

    @Test fun malformedWorkNeverCallsGoogleHealth() = runTest {
        assertEquals(Result.failure(), worker(0, "").doWork())
        verify(auth, never()).getAccessToken()
        verify(auth, never()).deleteFoodLog(any())
        verifyNoInteractions(feedback)
    }

    @Test fun restartedWorkBeyondRetryLimitNeverSendsAnotherRequest() = runTest {
        assertEquals(Result.failure(), worker(4).doWork())
        verify(auth, never()).getAccessToken(); verify(auth, never()).deleteFoodLog(any())
        verify(feedback).record("users/test-user/dataTypes/nutrition-log/dataPoints/7")
    }
}
