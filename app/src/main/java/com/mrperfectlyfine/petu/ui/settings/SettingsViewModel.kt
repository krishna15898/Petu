package com.mrperfectlyfine.petu.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mrperfectlyfine.petu.core.ai.catalog.ModelCatalog
import com.mrperfectlyfine.petu.core.ai.provider.ProviderId
import com.mrperfectlyfine.petu.core.ai.provider.local.ModelManager
import com.mrperfectlyfine.petu.core.ai.settings.AiSettings
import com.mrperfectlyfine.petu.core.backup.AutoBackupScheduler
import com.mrperfectlyfine.petu.core.backup.BackupStateException
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import com.mrperfectlyfine.petu.core.common.toUserMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.mrperfectlyfine.petu.core.ai.settings.AiMiniApp
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val aiSettings: AiSettings,
    private val autoBackupScheduler: AutoBackupScheduler,
    val modelManager: ModelManager,
    private val feedback: ActionFeedback,
    private val backupStateGate: BackupStateGate,
    private val modelRunTimings: com.mrperfectlyfine.petu.core.ai.timing.ModelRunTimings,
) : ViewModel() {

    val modelSelection = aiSettings.modelSelection
    private val selectedApp = MutableStateFlow(AiMiniApp.NUTRITION)
    val selectedMiniApp = selectedApp.asStateFlow()
    private val settingsChanges = Mutex()

    fun onMiniAppSelected(miniApp: AiMiniApp) { selectedApp.value = miniApp }

    fun onUseSameModelForAllChanged(enabled: Boolean) {
        val app = selectedApp.value
        saveSelection("AI model preferences saved") { aiSettings.setUseSameModelForAll(enabled, app) }
    }
    val modelTimings = modelRunTimings.runs
    private val storageRefresh = MutableStateFlow(0)
    val availableModelStorage by lazy {
        combine(
            combine(ModelCatalog.offeredModels.filter { it.local != null }.map { modelManager.downloadState(it.id) }) {
                it.toList()
            },
            storageRefresh,
        ) { _, _ -> modelManager.availableStorageBytes() }
            .flowOn(Dispatchers.IO)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    }

    fun refreshModelStorage() { storageRefresh.value++ }
    fun onModelSelected(modelId: String) {
        val model = ModelCatalog.find(modelId) ?: return
        if (model.provider == ProviderId.LOCAL && !modelManager.isRuntimeCompatible) {
            feedback.show(com.mrperfectlyfine.petu.core.common.AppError.Llm.IncompatibleLocalRuntime.toUserMessage())
            return
        }
        if (model.provider == ProviderId.LOCAL && !modelManager.isDownloaded(modelId)) {
            feedback.show("Download this local model before selecting it")
            return
        }
        if (model.provider == ProviderId.CHATGPT) {
            feedback.show("ChatGPT account sign-in is no longer available. Choose another model explicitly.")
            return
        }
        val app = selectedApp.value
        saveSelection("AI model selected") { aiSettings.selectModel(app, modelId) }
    }

    private fun saveSelection(message: String, change: suspend () -> Unit) {
        val generation = try {
            backupStateGate.captureCommandGeneration()
        } catch (blocked: BackupStateException) {
            feedback.show(blocked.message ?: "Wait for restore to finish.")
            return
        }
        viewModelScope.launch {
            try {
                settingsChanges.withLock {
                    backupStateGate.withStableState(generation) { change() }
                    autoBackupScheduler.requestBackup()
                }
                feedback.show(message)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (blocked: BackupStateException) {
                feedback.show(blocked.message ?: "Review the restored data before trying again.")
            } catch (_: Exception) {
                feedback.show("Couldn't save the AI model. Please try again.")
            }
        }
    }

    fun downloadLocalModel(modelId: String) {
        if (!modelManager.isRuntimeCompatible) {
            feedback.show(com.mrperfectlyfine.petu.core.common.AppError.Llm.IncompatibleLocalRuntime.toUserMessage())
            return
        }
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
            val selection = aiSettings.modelSelection.first()
            feedback.show(if (selection.defaultModelId == modelId || modelId in selection.miniAppModelIds.values)
                "Selected model deleted · download it again or choose another model" else "Local model deleted")
        }
    }
}
