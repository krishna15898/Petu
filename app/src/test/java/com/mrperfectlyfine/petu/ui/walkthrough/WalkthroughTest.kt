package com.mrperfectlyfine.petu.ui.walkthrough

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.ViewModelStore
import com.mrperfectlyfine.petu.core.datastore.DataStoreFactory
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import com.mrperfectlyfine.petu.data.preferences.WalkthroughSettings
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import org.junit.*
import org.junit.Assert.*
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.mockito.kotlin.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class WalkthroughTest {
    @get:Rule val files = TemporaryFolder()
    private val models = ViewModelStore()
    @Before fun prepare() { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    @After fun close() { models.clear(); Dispatchers.resetMain() }

    @Test fun completionSurvivesARealPreferencesStoreReopen() = runBlocking {
        val file = File(files.root, "walkthrough.preferences_pb")
        suspend fun useStore(action: suspend (WalkthroughSettings) -> Unit) {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            try {
                val data = PreferenceDataStoreFactory.create(scope = scope, produceFile = { file })
                val factory = mock<DataStoreFactory>()
                whenever(factory.forFeature("walkthrough")).thenReturn(data)
                action(WalkthroughSettings(factory))
            } finally { scope.coroutineContext[Job]!!.cancelAndJoin() }
        }
        useStore { assertFalse(it.isCompleted()); it.complete(); assertTrue(it.isCompleted()) }
        useStore { assertTrue(it.isCompleted()) }
    }
    @Test fun failedCompletionWriteLetsUserContinueWithoutPretendingItWasSaved() = runTest {
        val settings = mock<WalkthroughSettings>()
        whenever(settings.isCompleted()).thenReturn(false)
        whenever(settings.complete()).thenThrow(IllegalStateException("synthetic storage failure"))
        val feedback = mock<ActionFeedback>()
        val model = WalkthroughViewModel(settings, feedback)
        models.put("intro", model)
        assertTrue(model.state.value.showIntroduction)
        model.finish()
        assertFalse(model.state.value.showIntroduction)
        assertFalse(model.state.value.saving)
        verify(feedback).show(any())
        verify(settings, times(1)).complete()
        val reopened = WalkthroughViewModel(settings, mock())
        models.put("reopened", reopened)
        assertTrue(reopened.state.value.showIntroduction)
    }
    @Test fun completedInstallDoesNotShowTheIntroductionAgain() = runTest {
        val settings = mock<WalkthroughSettings>()
        whenever(settings.isCompleted()).thenReturn(true)
        val model = WalkthroughViewModel(settings, mock())
        models.put("intro", model)
        assertTrue(model.state.value.loaded)
        assertFalse(model.state.value.showIntroduction)
        verify(settings, never()).complete()
    }
    @Test fun failedPreferenceReadDoesNotBlockExistingRecordsOrWriteADefault() = runTest {
        val settings = mock<WalkthroughSettings>()
        whenever(settings.isCompleted()).thenThrow(IllegalStateException("synthetic read failure"))
        val feedback = mock<ActionFeedback>()
        val model = WalkthroughViewModel(settings, feedback)
        models.put("intro", model)
        assertTrue(model.state.value.loaded)
        assertFalse(model.state.value.showIntroduction)
        verify(settings, never()).complete()
        verify(feedback).show(any())
    }
}
