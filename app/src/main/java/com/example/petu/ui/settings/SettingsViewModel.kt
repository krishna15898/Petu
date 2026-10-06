package com.example.petu.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.petu.core.ai.catalog.ModelCatalog
import com.example.petu.core.ai.provider.ProviderId
import com.example.petu.core.ai.provider.local.ModelManager
import com.example.petu.core.ai.provider.chatgpt.ChatGptAccountRepository
import com.example.petu.core.ai.settings.AiSettings
import com.example.petu.core.common.AppResult
import com.example.petu.core.common.toUserMessage
import com.example.petu.core.backup.AutoBackupScheduler
import com.example.petu.core.ui.feedback.ActionFeedback
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val aiSettings: AiSettings,
    private val autoBackupScheduler: AutoBackupScheduler,
    val modelManager: ModelManager,
    private val feedback: ActionFeedback,
    private val chatGpt: ChatGptAccountRepository,
) : ViewModel() {

    val selectedModelId = aiSettings.defaultModelId
    val chatGptAccount = chatGpt.state
    private var signInJob: Job? = null

    init {
        if (chatGpt.state.value.planAllowed) refreshChatGptModels()
    }

    fun onModelSelected(modelId: String) {
        val model = ModelCatalog.find(modelId) ?: return
        if (model.provider == ProviderId.LOCAL && !modelManager.isDownloaded(modelId)) {
            feedback.show("Download this local model before selecting it")
            return
        }
        if (model.provider == ProviderId.CHATGPT &&
            (!chatGpt.state.value.planAllowed || chatGpt.state.value.models.none { it.id == modelId })) {
            feedback.show("Connect ChatGPT and refresh its available models before selecting one")
            return
        }
        viewModelScope.launch {
            aiSettings.setDefaultModelId(modelId)
            autoBackupScheduler.requestBackup()
            feedback.show("AI model selected")
        }
    }

    fun signInWithChatGpt(openBrowser: (String) -> Unit) {
        if (signInJob?.isActive == true) return
        signInJob = viewModelScope.launch {
            when (val result = chatGpt.signIn(backgroundConsent = true) { url ->
                withContext(Dispatchers.Main) { openBrowser(url) }
            }) {
                is AppResult.Failure -> feedback.show(result.error.toUserMessage())
                is AppResult.Success -> feedback.show("ChatGPT connected · choose a model to use it")
            }
        }
    }

    fun cancelChatGptSignIn() { signInJob?.cancel() }

    fun refreshChatGptModels() {
        viewModelScope.launch {
            val result = chatGpt.refreshModels()
            if (result is AppResult.Failure) feedback.show(result.error.toUserMessage())
        }
    }

    fun disconnectChatGpt() {
        signInJob?.cancel()
        viewModelScope.launch {
            when (val result = chatGpt.disconnect()) {
                is AppResult.Failure -> feedback.show(result.error.toUserMessage())
                is AppResult.Success -> feedback.show("ChatGPT signed out · reconnect to use the selected ChatGPT model")
            }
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
            if (aiSettings.defaultModelId.first() == modelId) {
                aiSettings.setDefaultModelId(ModelCatalog.default.id)
                autoBackupScheduler.requestBackup()
                feedback.show("Local model deleted · switched to ${ModelCatalog.default.displayName}")
            } else {
                feedback.show("Local model deleted")
            }
        }
    }
}
