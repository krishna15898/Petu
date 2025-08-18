package com.example.petu.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.petu.domain.repository.FitbitAuthRepository
import com.example.petu.domain.repository.UserPreferencesRepository
import com.example.petu.domain.service.AutoBackupService
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val preferencesRepository: UserPreferencesRepository,
    private val autoBackupService: AutoBackupService,
    private val fitbitAuthRepository: FitbitAuthRepository
) : ViewModel() {

    val userPreferences = preferencesRepository.userPreferences

    fun onModelSelected(modelId: String) {
        viewModelScope.launch {
            preferencesRepository.updateSelectedModel(modelId)
            autoBackupService.triggerAutoBackup()
        }
    }

    fun invalidateFitbitToken() {
        viewModelScope.launch {
            fitbitAuthRepository.invalidateAccessTokenForTesting()
        }
    }
}
