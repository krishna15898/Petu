package com.example.petu.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.petu.core.backup.AutoBackupPreferences
import com.example.petu.core.backup.BackupContributorRegistry
import com.example.petu.core.backup.BackupEngine
import com.example.petu.core.common.AppResult
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface BackupRestoreUiState {
    data object Idle : BackupRestoreUiState
    data object InProgress : BackupRestoreUiState
    data class Success(val message: String) : BackupRestoreUiState
    data class Error(val message: String) : BackupRestoreUiState
}

data class AutoBackupUiState(
    val isEnabled: Boolean = false,
    val shouldOverride: Boolean = true,
    val folderUri: String? = null,
)

@HiltViewModel
class BackupRestoreViewModel @Inject constructor(
    private val backupEngine: BackupEngine,
    private val contributorRegistry: BackupContributorRegistry,
    private val autoBackupPreferences: AutoBackupPreferences,
    @param:ApplicationContext private val context: Context,
) : ViewModel() {

    private val _uiState = MutableStateFlow<BackupRestoreUiState>(BackupRestoreUiState.Idle)
    val uiState = _uiState.asStateFlow()

    val autoBackupState: StateFlow<AutoBackupUiState> = combine(
        autoBackupPreferences.isEnabled,
        autoBackupPreferences.shouldOverride,
        autoBackupPreferences.folderUri,
    ) { isEnabled, shouldOverride, folderUri ->
        AutoBackupUiState(isEnabled, shouldOverride, folderUri)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), AutoBackupUiState())

    fun exportData(uri: Uri) {
        viewModelScope.launch {
            _uiState.value = BackupRestoreUiState.InProgress
            try {
                val appVersionCode = context.packageManager
                    .getPackageInfo(context.packageName, 0)
                    .longVersionCode
                    .toInt()
                val outputStream = context.contentResolver.openOutputStream(uri)
                if (outputStream == null) {
                    _uiState.value = BackupRestoreUiState.Error("Could not open the selected file.")
                    return@launch
                }
                val result = outputStream.use {
                    backupEngine.export(it, contributorRegistry.all, appVersionCode)
                }
                _uiState.value = when (result) {
                    is AppResult.Success -> BackupRestoreUiState.Success("Export successful!")
                    is AppResult.Failure -> BackupRestoreUiState.Error("Export failed: ${result.error}")
                }
            } catch (e: Exception) {
                _uiState.value = BackupRestoreUiState.Error("Export failed: ${e.message}")
            }
        }
    }

    fun importData(uri: Uri) {
        viewModelScope.launch {
            _uiState.value = BackupRestoreUiState.InProgress
            try {
                val inputStream = context.contentResolver.openInputStream(uri)
                if (inputStream == null) {
                    _uiState.value = BackupRestoreUiState.Error("Could not read from the selected file.")
                    return@launch
                }
                val result = inputStream.use {
                    backupEngine.import(it, contributorRegistry.all)
                }
                _uiState.value = when (result) {
                    is AppResult.Success -> BackupRestoreUiState.Success("Import successful! All data has been replaced.")
                    is AppResult.Failure -> BackupRestoreUiState.Error("Import failed: ${result.error}")
                }
            } catch (e: Exception) {
                _uiState.value = BackupRestoreUiState.Error("Import failed: ${e.message}")
            }
        }
    }

    fun resetState() {
        _uiState.value = BackupRestoreUiState.Idle
    }

    fun onAutoBackupToggled(isEnabled: Boolean) {
        viewModelScope.launch { autoBackupPreferences.setEnabled(isEnabled) }
    }

    fun onOverrideToggled(shouldOverride: Boolean) {
        viewModelScope.launch { autoBackupPreferences.setShouldOverride(shouldOverride) }
    }

    fun onFolderSelected(uri: Uri) {
        val takeFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        context.contentResolver.takePersistableUriPermission(uri, takeFlags)
        viewModelScope.launch { autoBackupPreferences.setFolderUri(uri.toString()) }
    }
}
