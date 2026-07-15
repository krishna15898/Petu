package com.example.petu.ui.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.petu.core.ai.settings.AiSettings
import com.example.petu.core.integrations.fitbit.FitbitConnectLauncher
import com.example.petu.feature.nutrition.domain.repository.UserPreferencesRepository
import com.example.petu.feature.nutrition.domain.service.AutoBackupService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val preferencesRepository: UserPreferencesRepository,
    private val aiSettings: AiSettings,
    private val autoBackupService: AutoBackupService,
    private val fitbitConnectLauncher: FitbitConnectLauncher,
) : ViewModel() {

    val userPreferences = preferencesRepository.userPreferences
    val selectedModelId = aiSettings.defaultModelId

    fun onModelSelected(modelId: String) {
        viewModelScope.launch {
            aiSettings.setDefaultModelId(modelId)
            autoBackupService.triggerAutoBackup()
        }
    }

    fun connectFitbit(context: Context) {
        fitbitConnectLauncher.launch(context)
    }
}
