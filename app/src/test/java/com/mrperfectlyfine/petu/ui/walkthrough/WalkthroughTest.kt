package com.mrperfectlyfine.petu.ui.walkthrough

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.ViewModelStore
import androidx.work.Operation
import com.google.common.util.concurrent.ListenableFuture
import com.mrperfectlyfine.petu.core.ai.provider.local.ModelDownloadState
import com.mrperfectlyfine.petu.core.ai.provider.local.ModelManager
import com.mrperfectlyfine.petu.core.ai.settings.AiMiniApp
import com.mrperfectlyfine.petu.core.ai.settings.AiSettings
import com.mrperfectlyfine.petu.core.backup.AutoBackupScheduler
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.datastore.DataStoreFactory
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import com.mrperfectlyfine.petu.data.preferences.WalkthroughSettings
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.test.*
import kotlinx.coroutines.flow.flowOf
import org.junit.*
import org.junit.Assert.*
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.mockito.kotlin.*
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class WalkthroughTest {
    @get:Rule val files = TemporaryFolder()
    private val models = ViewModelStore()
    @Before fun prepare() { Dispatchers.setMain(UnconfinedTestDispatcher()) }
    @After fun close() { models.clear(); Dispatchers.resetMain() }

    private fun walkthrough(
        settings: WalkthroughSettings,
        feedback: ActionFeedback = mock(),
        manager: ModelManager = mock(),
        aiSettings: AiSettings = mock(),
        backup: AutoBackupScheduler = mock(),
    ) = WalkthroughViewModel(settings, feedback, manager, aiSettings,
        BackupStateGate(RuntimeEnvironment.getApplication()), backup)

    @Test fun choosingAModelQueuesItsDownloadAndSelectsItWithoutWaitingForTheFile() = runTest {
        val settings = mock<WalkthroughSettings>()
        whenever(settings.isCompleted()).thenReturn(false)
        val manager = mock<ModelManager>()
        val aiSettings = mock<AiSettings>()
        val backup = mock<AutoBackupScheduler>()
        val modelId = "local-gemma4-e2b"
        val operation = mock<Operation>()
        val result = mock<ListenableFuture<Operation.State.SUCCESS>>()
        whenever(result.isDone).thenReturn(true)
        whenever(result.get()).thenReturn(Operation.SUCCESS)
        whenever(operation.result).thenReturn(result)
        whenever(manager.isRuntimeCompatible).thenReturn(true)
        whenever(manager.downloadState(modelId)).thenReturn(flowOf(ModelDownloadState.NotDownloaded))
        whenever(manager.requestDownload(modelId)).thenReturn(operation)
        val model = walkthrough(settings, manager = manager, aiSettings = aiSettings, backup = backup)
        models.put("intro", model)

        runCurrent()
        assertTrue(model.state.value.showIntroduction)
        model.chooseLocalModel(modelId)
        runCurrent()
        assertNull(model.state.value.modelError)

        inOrder(manager, aiSettings, backup) {
            verify(manager).requestDownload(modelId)
            verify(aiSettings).selectModel(AiMiniApp.NUTRITION, modelId)
            verify(backup).requestBackup()
        }
        assertTrue(model.state.value.showIntroduction)
        assertFalse(model.state.value.choosingModel)
    }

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
        val model = walkthrough(settings, feedback)
        models.put("intro", model)
        assertTrue(model.state.value.showIntroduction)
        model.finish()
        assertFalse(model.state.value.showIntroduction)
        assertFalse(model.state.value.saving)
        verify(feedback).show(any())
        verify(settings, times(1)).complete()
        val reopened = walkthrough(settings)
        models.put("reopened", reopened)
        assertTrue(reopened.state.value.showIntroduction)
    }
    @Test fun completedInstallDoesNotShowTheIntroductionAgain() = runTest {
        val settings = mock<WalkthroughSettings>()
        whenever(settings.isCompleted()).thenReturn(true)
        val model = walkthrough(settings)
        models.put("intro", model)
        assertTrue(model.state.value.loaded)
        assertFalse(model.state.value.showIntroduction)
        verify(settings, never()).complete()
    }
    @Test fun failedPreferenceReadDoesNotBlockExistingRecordsOrWriteADefault() = runTest {
        val settings = mock<WalkthroughSettings>()
        whenever(settings.isCompleted()).thenThrow(IllegalStateException("synthetic read failure"))
        val feedback = mock<ActionFeedback>()
        val model = walkthrough(settings, feedback)
        models.put("intro", model)
        assertTrue(model.state.value.loaded)
        assertFalse(model.state.value.showIntroduction)
        verify(settings, never()).complete()
        verify(feedback).show(any())
    }
}
