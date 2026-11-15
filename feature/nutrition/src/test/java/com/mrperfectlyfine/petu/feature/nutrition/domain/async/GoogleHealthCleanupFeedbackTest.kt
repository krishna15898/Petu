package com.mrperfectlyfine.petu.feature.nutrition.domain.async

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.mrperfectlyfine.petu.core.datastore.DataStoreFactory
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
class GoogleHealthCleanupFeedbackTest {
    @get:Rule val files = TemporaryFolder()
    @Before fun prepare() { Dispatchers.setMain(StandardTestDispatcher()); ShadowToast.reset() }
    @After fun close() { Dispatchers.resetMain() }

    @Test fun headlessFailureSurvivesProcessStoreReopenUntilForegroundToastIsAcknowledged() = runTest {
        val file = File(files.root, "fitbit_cleanup_feedback.preferences_pb")
        suspend fun useStore(action: suspend (GoogleHealthCleanupFeedback) -> Unit) {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val store = PreferenceDataStoreFactory.create(scope = scope, produceFile = { file })
            val factory = mock<DataStoreFactory>()
            whenever(factory.forFeature("fitbit_cleanup_feedback")).thenReturn(store)
            val receipts = GoogleHealthCleanupFeedback(factory, RuntimeEnvironment.getApplication(), StandardTestDispatcher(testScheduler))
            try { action(receipts) }
            finally { receipts.onAppForegroundChanged(false); scope.coroutineContext[Job]!!.cancelAndJoin() }
        }
        useStore {
            it.record("users/test-user/dataTypes/nutrition-log/dataPoints/77")
            assertEquals(setOf("users/test-user/dataTypes/nutrition-log/dataPoints/77"), it.pending.first())
            assertNull(ShadowToast.getTextOfLatestToast())
        }
        useStore {
            assertEquals(setOf("users/test-user/dataTypes/nutrition-log/dataPoints/77"), it.pending.first())
            assertNull(ShadowToast.getTextOfLatestToast())
            it.onAppForegroundChanged(true)
            it.pending.first { pending -> pending.isEmpty() }
            assertEquals(GoogleHealthMealDeletionScheduler.FAILURE_MESSAGE, ShadowToast.getTextOfLatestToast())
            assertEquals(1, ShadowToast.shownToastCount())
        }
        useStore { assertTrue(it.pending.first().isEmpty()) }
        assertEquals(1, ShadowToast.shownToastCount())
    }
}
