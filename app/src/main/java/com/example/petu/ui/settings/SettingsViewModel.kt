package com.example.petu.ui.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.petu.core.ai.provider.local.ModelManager
import com.example.petu.core.ai.settings.AiSettings
import com.example.petu.core.backup.AutoBackupScheduler
import com.example.petu.core.integrations.fitbit.FitbitConnectLauncher
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val aiSettings: AiSettings,
    private val autoBackupScheduler: AutoBackupScheduler,
    private val fitbitConnectLauncher: FitbitConnectLauncher,
    val modelManager: ModelManager,
) : ViewModel() {

    val selectedModelId = aiSettings.defaultModelId

    fun onModelSelected(modelId: String) {
        viewModelScope.launch {
            aiSettings.setDefaultModelId(modelId)
            autoBackupScheduler.requestBackup()
        }
    }

    fun downloadLocalModel(modelId: String) = modelManager.requestDownload(modelId)

    fun cancelLocalModelDownload(modelId: String) = modelManager.cancelDownload(modelId)

    fun deleteLocalModel(modelId: String) = modelManager.delete(modelId)

    fun connectFitbit(context: Context) {
        fitbitConnectLauncher.launch(context)
    }
}
