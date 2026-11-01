package com.example.petu.feature.nutrition.domain.async

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.example.petu.core.datastore.DataStoreFactory
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.*
import org.junit.*
import org.junit.Assert.*
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.mockito.kotlin.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowToast

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class FitbitCleanupFeedbackTest {
    @get:Rule val files = TemporaryFolder()
    @Before fun prepare() { Dispatchers.setMain(StandardTestDispatcher()); ShadowToast.reset() }
    @After fun close() { Dispatchers.resetMain() }

    @Test fun headlessFailureSurvivesProcessStoreReopenUntilForegroundToastIsAcknowledged() = runTest {
        val file = File(files.root, "fitbit_cleanup_feedback.preferences_pb")
        suspend fun useStore(action: suspend (FitbitCleanupFeedback) -> Unit) {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val store = PreferenceDataStoreFactory.create(scope = scope, produceFile = { file })
            val factory = mock<DataStoreFactory>()
            whenever(factory.forFeature("fitbit_cleanup_feedback")).thenReturn(store)
            val receipts = FitbitCleanupFeedback(factory, RuntimeEnvironment.getApplication(), StandardTestDispatcher(testScheduler))
            try { action(receipts) }
            finally { receipts.onAppForegroundChanged(false); scope.coroutineContext[Job]!!.cancelAndJoin() }
        }
        useStore {
            it.record(77)
            assertEquals(setOf("77"), it.pending.first())
            assertNull(ShadowToast.getTextOfLatestToast())
        }
        useStore {
            assertEquals(setOf("77"), it.pending.first())
            assertNull(ShadowToast.getTextOfLatestToast())
            it.onAppForegroundChanged(true)
            it.pending.first { pending -> pending.isEmpty() }
            assertEquals(FitbitMealDeletionScheduler.FAILURE_MESSAGE, ShadowToast.getTextOfLatestToast())
            assertEquals(1, ShadowToast.shownToastCount())
        }
        useStore { assertTrue(it.pending.first().isEmpty()) }
        assertEquals(1, ShadowToast.shownToastCount())
    }
}
