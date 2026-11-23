package com.mrperfectlyfine.petu.ui.walkthrough

import androidx.lifecycle.viewModelScope
import androidx.work.await
import com.mrperfectlyfine.petu.core.ai.catalog.ModelCatalog
import com.mrperfectlyfine.petu.core.ai.provider.local.ModelDownloadState
import com.mrperfectlyfine.petu.core.ai.provider.local.ModelManager
import com.mrperfectlyfine.petu.core.ai.settings.AiMiniApp
import com.mrperfectlyfine.petu.core.ai.settings.AiSettings
import com.mrperfectlyfine.petu.core.backup.AutoBackupScheduler
import com.mrperfectlyfine.petu.core.backup.BackupStateException
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import com.mrperfectlyfine.petu.core.ui.mvi.PetuViewModel
import com.mrperfectlyfine.petu.data.preferences.WalkthroughSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class WalkthroughState(
    val loaded: Boolean = false,
    val showIntroduction: Boolean = false,
    val saving: Boolean = false,
    val choosingModel: Boolean = false,
    val modelError: String? = null,
)

@HiltViewModel
class WalkthroughViewModel @Inject constructor(
    private val settings: WalkthroughSettings,
    private val feedback: ActionFeedback,
    val modelManager: ModelManager,
    private val aiSettings: AiSettings,
    private val backupStateGate: BackupStateGate,
    private val autoBackupScheduler: AutoBackupScheduler,
) : PetuViewModel<WalkthroughState, Nothing>(WalkthroughState()) {
    val selectedModelId = aiSettings.modelIdFor(AiMiniApp.NUTRITION)

    init {
        viewModelScope.launch {
            try {
                val completed = settings.isCompleted()
                setState { copy(loaded = true, showIntroduction = !completed) }
            }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) {
                // An optional introduction must not block access to existing records.
                setState { copy(loaded = true) }
                feedback.show("Couldn't load the introduction. You can open App walkthrough in Settings.")
            }
        }
    }

    fun chooseLocalModel(modelId: String) {
        val current = state.value
        if (!current.showIntroduction || current.choosingModel || current.saving ||
            !modelManager.isRuntimeCompatible || ModelCatalog.find(modelId)?.local == null
        ) return
        val generation = try {
            backupStateGate.captureCommandGeneration()
        } catch (blocked: BackupStateException) {
            setState { copy(modelError = blocked.message) }
            return
        }
        setState { copy(choosingModel = true, modelError = null) }
        viewModelScope.launch {
            try {
                backupStateGate.withStableState(generation) {
                    when (modelManager.downloadState(modelId).first()) {
                        ModelDownloadState.Downloaded, is ModelDownloadState.Downloading -> Unit
                        else -> checkNotNull(modelManager.requestDownload(modelId)).await()
                    }
                    aiSettings.selectModel(AiMiniApp.NUTRITION, modelId)
                }
                autoBackupScheduler.requestBackup()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                setState { copy(modelError = "Couldn't set up the model. Please try again.") }
            } finally {
                setState { copy(choosingModel = false) }
            }
        }
    }

    fun finish() {
        if (state.value.saving) return
        setState { copy(saving = true) }
        viewModelScope.launch {
            try {
                settings.complete()
                setState { copy(showIntroduction = false, saving = false) }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) {
                // The introduction is optional, including when device storage is full.
                // Do not mark it completed in memory as though the write succeeded.
                setState { copy(showIntroduction = false, saving = false) }
                feedback.show("Couldn't save your choice. The introduction may appear again next time.")
            }
        }
    }
}
