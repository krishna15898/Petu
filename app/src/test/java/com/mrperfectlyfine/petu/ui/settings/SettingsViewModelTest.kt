package com.mrperfectlyfine.petu.ui.settings

import android.os.Looper
import androidx.lifecycle.ViewModelStore
import com.mrperfectlyfine.petu.core.ai.provider.local.ModelManager
import com.mrperfectlyfine.petu.core.ai.settings.AiSettings
import com.mrperfectlyfine.petu.core.backup.AutoBackupScheduler
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE, application = android.app.Application::class)
class SettingsViewModelTest {
    @Test fun deletingSelectedLocalModelOrSelectingRetiredAccountCannotEnableApiBilling() = runBlocking {
        val settings = mock<AiSettings>()
        val models = mock<ModelManager>()
        val backup = mock<AutoBackupScheduler>()
        val localId = "local-gemma4-e2b"
        whenever(settings.modelSelection).thenReturn(flowOf(com.mrperfectlyfine.petu.core.ai.settings.AiModelSelection("gpt-6-sol", false,
            mapOf(com.mrperfectlyfine.petu.core.ai.settings.AiMiniApp.SPENDS to localId))))
        val viewModel = SettingsViewModel(settings, backup, models, ActionFeedback(), mock<BackupStateGate>(), mock { on { runs } doReturn kotlinx.coroutines.flow.flowOf(emptyList()) })
        val store = ViewModelStore()
        store.put("settings", viewModel)
        try {
            viewModel.deleteLocalModel(localId)
            viewModel.onModelSelected("chatgpt/gpt-5.4")
            shadowOf(Looper.getMainLooper()).idle()
            verify(models).delete(localId)
            verify(settings, never()).setDefaultModelId(any())
            verify(settings, never()).selectModel(any(), any())
            verify(backup, never()).requestBackup()
        } finally {
            store.clear()
        }
    }
    @Test fun choicesAndSharedModeChangesStayBoundToTheMiniAppSelectedAtTapTime() = runBlocking {
        val settings = mock<AiSettings>()
        whenever(settings.modelSelection).thenReturn(flowOf(com.mrperfectlyfine.petu.core.ai.settings.AiModelSelection("gpt-6-sol", false)))
        val models = mock<ModelManager>()
        whenever(models.isDownloaded("local-gemma4-e2b")).thenReturn(true)
        whenever(models.isRuntimeCompatible).thenReturn(true)
        val backup = mock<AutoBackupScheduler>()
        val vm = SettingsViewModel(settings, backup, models, ActionFeedback(),
            BackupStateGate(org.robolectric.RuntimeEnvironment.getApplication()),
            mock { on { runs } doReturn flowOf(emptyList()) })
        val store = ViewModelStore(); store.put("settings", vm)
        try {
            vm.onMiniAppSelected(com.mrperfectlyfine.petu.core.ai.settings.AiMiniApp.SPENDS)
            vm.onModelSelected("local-gemma4-e2b")
            vm.onUseSameModelForAllChanged(true)
            vm.onMiniAppSelected(com.mrperfectlyfine.petu.core.ai.settings.AiMiniApp.NUTRITION)
            vm.onModelSelected("gpt-6-sol")
            shadowOf(Looper.getMainLooper()).idle()
            org.mockito.kotlin.inOrder(settings) {
                verify(settings).selectModel(com.mrperfectlyfine.petu.core.ai.settings.AiMiniApp.SPENDS, "local-gemma4-e2b")
                verify(settings).setUseSameModelForAll(true, com.mrperfectlyfine.petu.core.ai.settings.AiMiniApp.SPENDS)
                verify(settings).selectModel(com.mrperfectlyfine.petu.core.ai.settings.AiMiniApp.NUTRITION, "gpt-6-sol")
            }
            verify(backup, org.mockito.kotlin.times(3)).requestBackup()
            verify(settings, never()).setDefaultModelId(any())
        } finally { store.clear() }
    }

    @Test fun incompatibleLocalModelCannotBeSelectedOrDownloadedEvenWhenItsFileExists() {
        val settings = mock<AiSettings>()
        whenever(settings.modelSelection).thenReturn(flowOf(com.mrperfectlyfine.petu.core.ai.settings.AiModelSelection("gpt-6-sol")))
        val models = mock<ModelManager>()
        whenever(models.isDownloaded("local-gemma4-e2b")).thenReturn(true)
        whenever(models.isRuntimeCompatible).thenReturn(false)
        val backup = mock<AutoBackupScheduler>()
        val vm = SettingsViewModel(settings, backup, models, ActionFeedback(), mock(), mock { on { runs } doReturn flowOf(emptyList()) })
        vm.onModelSelected("local-gemma4-e2b")
        vm.downloadLocalModel("local-gemma4-e2b")
        verify(models, never()).requestDownload(any())
        runBlocking { verify(settings, never()).selectModel(any(), any()) }
        verify(backup, never()).requestBackup()
    }

}
