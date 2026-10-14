package com.example.petu.ui.settings

import android.os.Looper
import androidx.lifecycle.ViewModelStore
import com.example.petu.core.ai.provider.local.ModelManager
import com.example.petu.core.ai.settings.AiSettings
import com.example.petu.core.backup.AutoBackupScheduler
import com.example.petu.core.backup.BackupStateGate
import com.example.petu.core.ui.feedback.ActionFeedback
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
        whenever(settings.defaultModelId).thenReturn(flowOf(localId))
        val viewModel = SettingsViewModel(settings, backup, models, ActionFeedback(), mock<BackupStateGate>(), mock { on { runs } doReturn kotlinx.coroutines.flow.flowOf(emptyList()) })
        val store = ViewModelStore()
        store.put("settings", viewModel)
        try {
            viewModel.deleteLocalModel(localId)
            viewModel.onModelSelected("chatgpt/gpt-5.4")
            shadowOf(Looper.getMainLooper()).idle()
            verify(models).delete(localId)
            verify(settings, never()).setDefaultModelId(any())
            verify(backup, never()).requestBackup()
        } finally {
            store.clear()
        }
    }
}
