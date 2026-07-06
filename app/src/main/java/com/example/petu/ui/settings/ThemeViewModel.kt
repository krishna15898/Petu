package com.example.petu.ui.settings

import androidx.lifecycle.viewModelScope
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.data.preferences.Theme
import com.example.petu.data.preferences.ThemeSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ThemeUiState(val theme: Theme = Theme.SYSTEM)

sealed interface ThemeEffect

@HiltViewModel
class ThemeViewModel @Inject constructor(
    private val themeSettings: ThemeSettings
) : PetuViewModel<ThemeUiState, ThemeEffect>(ThemeUiState()) {

    init {
        viewModelScope.launch {
            themeSettings.theme.collect { theme -> setState { copy(theme = theme) } }
        }
    }

    fun setTheme(theme: Theme) {
        viewModelScope.launch {
            themeSettings.setTheme(theme)
        }
    }
}
