package com.example.petu.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.petu.core.ai.settings.AiSettings
import com.example.petu.domain.repository.FitbitAuthRepository
import com.example.petu.domain.repository.UserPreferencesRepository
import com.example.petu.domain.service.AutoBackupService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val preferencesRepository: UserPreferencesRepository,
    private val aiSettings: AiSettings,
    private val autoBackupService: AutoBackupService,
    private val fitbitAuthRepository: FitbitAuthRepository
) : ViewModel() {

    val userPreferences = preferencesRepository.userPreferences
    val selectedModelId = aiSettings.defaultModelId

    fun onModelSelected(modelId: String) {
        viewModelScope.launch {
            aiSettings.setDefaultModelId(modelId)
            autoBackupService.triggerAutoBackup()
        }
    }
}
