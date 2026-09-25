package com.example.petu.ui.settings

import androidx.lifecycle.viewModelScope
import com.example.petu.core.backup.AutoBackupScheduler
import com.example.petu.core.designsystem.theme.AccentColor
import com.example.petu.core.ui.feedback.ActionFeedback
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.data.preferences.ThemeSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ThemeUiState(val accentColor: AccentColor = AccentColor.LILAC)

sealed interface ThemeEffect

@HiltViewModel
class ThemeViewModel @Inject constructor(
    private val themeSettings: ThemeSettings,
    private val autoBackupScheduler: AutoBackupScheduler,
    private val feedback: ActionFeedback,
) : PetuViewModel<ThemeUiState, ThemeEffect>(ThemeUiState()) {

    init {
        viewModelScope.launch {
            themeSettings.accentColor.collect { accentColor -> setState { copy(accentColor = accentColor) } }
        }
    }

    fun setAccentColor(accentColor: AccentColor) {
        viewModelScope.launch {
            themeSettings.setAccentColor(accentColor)
            autoBackupScheduler.requestBackup()
            feedback.show("${accentColor.label} theme selected")
        }
    }
}
