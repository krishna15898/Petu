package com.example.petu.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.petu.domain.repository.UserPreferencesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val preferencesRepository: UserPreferencesRepository
) : ViewModel() {

    val userPreferences = preferencesRepository.userPreferences

    fun onModelSelected(modelId: String) {
        viewModelScope.launch {
            preferencesRepository.updateSelectedModel(modelId)
        }
    }
}