package com.mrperfectlyfine.petu.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mrperfectlyfine.petu.core.ai.prompt.AiPromptOverride
import com.mrperfectlyfine.petu.core.ai.prompt.AiPromptStore
import com.mrperfectlyfine.petu.core.ai.task.AiPromptGroup
import com.mrperfectlyfine.petu.core.ai.task.LlmTask
import com.mrperfectlyfine.petu.core.backup.AutoBackupScheduler
import com.mrperfectlyfine.petu.core.backup.BackupStateException
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface AiPromptsState {
    data object Loading : AiPromptsState
    data object LoadFailed : AiPromptsState
    data class Ready(val overrides: Map<String, AiPromptOverride>) : AiPromptsState
}

@HiltViewModel
class AiPromptsViewModel @Inject constructor(
    groups: Set<@JvmSuppressWildcards AiPromptGroup>,
    private val promptStore: AiPromptStore,
    private val backupStateGate: BackupStateGate,
    private val autoBackupScheduler: AutoBackupScheduler,
    private val feedback: ActionFeedback,
) : ViewModel() {
    val groups = groups.sortedBy { it.miniApp.ordinal }
    private val mutableState = MutableStateFlow<AiPromptsState>(AiPromptsState.Loading)
    val state = mutableState.asStateFlow()
    private val mutableSaving = MutableStateFlow(false)
    val saving = mutableSaving.asStateFlow()

    init {
        load()
    }

    fun retry() {
        if (mutableState.value == AiPromptsState.LoadFailed) load()
    }

    private fun load() {
        mutableState.value = AiPromptsState.Loading
        viewModelScope.launch {
            try {
                promptStore.observe().collect { overrides ->
                    mutableState.value = AiPromptsState.Ready(overrides.associateBy { it.taskId })
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                mutableState.value = AiPromptsState.LoadFailed
            }
        }
    }

    fun save(task: LlmTask<*>, draft: String, baseVersion: Int) {
        if (mutableSaving.value) return
        val prompt = checkNotNull(task.prompt)
        val instructions = draft.trim()
        if (instructions.isBlank() || instructions.length > AiPromptOverride.MAX_LENGTH) return
        val generation = try {
            backupStateGate.captureCommandGeneration()
        } catch (blocked: BackupStateException) {
            feedback.show(blocked.message ?: "Wait for restore to finish.")
            return
        }
        val reset = instructions == prompt.instructions
        mutableSaving.value = true
        viewModelScope.launch {
            try {
                backupStateGate.withStableState(generation) {
                    if (reset) promptStore.reset(task.id)
                    else promptStore.save(AiPromptOverride(task.id, instructions, baseVersion))
                }
                autoBackupScheduler.requestBackup()
                feedback.show(if (reset) "Built-in prompt restored" else "Custom prompt saved")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (blocked: BackupStateException) {
                feedback.show(blocked.message ?: "Review the restored data before trying again.")
            } catch (_: Exception) {
                feedback.show("Couldn't save the prompt. Please try again.")
            } finally {
                mutableSaving.value = false
            }
        }
    }
}
