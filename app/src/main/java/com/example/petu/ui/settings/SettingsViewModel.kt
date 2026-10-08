package com.example.petu.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.petu.core.ai.catalog.ModelCatalog
import com.example.petu.core.ai.provider.ProviderId
import com.example.petu.core.ai.provider.local.ModelManager
import com.example.petu.core.ai.settings.AiSettings
import com.example.petu.core.backup.AutoBackupScheduler
import com.example.petu.core.ui.feedback.ActionFeedback
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val aiSettings: AiSettings,
    private val autoBackupScheduler: AutoBackupScheduler,
    val modelManager: ModelManager,
    private val feedback: ActionFeedback,
) : ViewModel() {

    val selectedModelId = aiSettings.defaultModelId
    fun onModelSelected(modelId: String) {
        val model = ModelCatalog.find(modelId) ?: return
        if (model.provider == ProviderId.LOCAL && !modelManager.isDownloaded(modelId)) {
            feedback.show("Download this local model before selecting it")
            return
        }
        if (model.provider == ProviderId.CHATGPT) {
            feedback.show("ChatGPT account sign-in is no longer available. Choose another model explicitly.")
            return
        }
        viewModelScope.launch {
            aiSettings.setDefaultModelId(modelId)
            autoBackupScheduler.requestBackup()
            feedback.show("AI model selected")
        }
    }

    fun downloadLocalModel(modelId: String) {
        modelManager.requestDownload(modelId)
        feedback.show("Model download started")
    }

    fun cancelLocalModelDownload(modelId: String) {
        modelManager.cancelDownload(modelId)
        feedback.show("Model download cancelled")
    }

    fun deleteLocalModel(modelId: String) {
        modelManager.delete(modelId)
        viewModelScope.launch {
            feedback.show(if (aiSettings.defaultModelId.first() == modelId)
                "Selected model deleted · download it again or choose another model" else "Local model deleted")
        }
    }
}
