package com.example.petu.ui.settings

import androidx.lifecycle.viewModelScope
import com.example.petu.core.designsystem.theme.AccentColor
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.data.preferences.ThemeSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ThemeUiState(val accentColor: AccentColor = AccentColor.LILAC)

sealed interface ThemeEffect

@HiltViewModel
class ThemeViewModel @Inject constructor(
    private val themeSettings: ThemeSettings
) : PetuViewModel<ThemeUiState, ThemeEffect>(ThemeUiState()) {

    init {
        viewModelScope.launch {
            themeSettings.accentColor.collect { accentColor -> setState { copy(accentColor = accentColor) } }
        }
    }

    fun setAccentColor(accentColor: AccentColor) {
        viewModelScope.launch {
            themeSettings.setAccentColor(accentColor)
        }
    }
}
