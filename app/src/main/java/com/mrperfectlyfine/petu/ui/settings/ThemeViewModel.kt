package com.mrperfectlyfine.petu.ui.settings

import androidx.lifecycle.viewModelScope
import com.mrperfectlyfine.petu.core.backup.AutoBackupScheduler
import com.mrperfectlyfine.petu.core.backup.BackupStateException
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.designsystem.theme.AccentColor
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import com.mrperfectlyfine.petu.core.ui.mvi.PetuViewModel
import com.mrperfectlyfine.petu.data.preferences.ThemeSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import javax.inject.Inject

data class ThemeUiState(val accentColor: AccentColor = AccentColor.LILAC)

sealed interface ThemeEffect

@HiltViewModel
class ThemeViewModel @Inject constructor(
    private val themeSettings: ThemeSettings,
    private val autoBackupScheduler: AutoBackupScheduler,
    private val feedback: ActionFeedback,
    private val backupStateGate: BackupStateGate,
) : PetuViewModel<ThemeUiState, ThemeEffect>(ThemeUiState()) {

    init {
        viewModelScope.launch {
            themeSettings.accentColor.collect { accentColor -> setState { copy(accentColor = accentColor) } }
        }
    }

    fun setAccentColor(accentColor: AccentColor) {
        val generation = try {
            backupStateGate.captureCommandGeneration()
        } catch (blocked: BackupStateException) {
            feedback.show(blocked.message ?: "Wait for restore to finish.")
            return
        }
        viewModelScope.launch {
            try {
                backupStateGate.withStableState(generation) { themeSettings.setAccentColor(accentColor) }
                autoBackupScheduler.requestBackup()
                feedback.show("${accentColor.label} theme selected")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (blocked: BackupStateException) {
                feedback.show(blocked.message ?: "Review the restored data before trying again.")
            } catch (_: Exception) {
                feedback.show("Couldn't save the theme. Please try again.")
            }
        }
    }
}
