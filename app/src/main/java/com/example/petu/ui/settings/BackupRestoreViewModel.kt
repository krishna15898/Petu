package com.example.petu.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.petu.core.backup.AutoBackupPreferences
import com.example.petu.core.backup.AutoBackupScheduler
import com.example.petu.core.backup.BackupContributorRegistry
import com.example.petu.core.backup.BackupCrypto
import com.example.petu.core.backup.BackupEngine
import com.example.petu.core.backup.BackupPassphraseStore
import com.example.petu.core.common.AppError
import com.example.petu.core.common.AppResult
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    val hasPassword: Boolean = false,
    val lastError: String? = null,
)

@HiltViewModel
class BackupRestoreViewModel @Inject constructor(
    private val backupEngine: BackupEngine,
    private val backupCrypto: BackupCrypto,
    private val passphraseStore: BackupPassphraseStore,
    private val contributorRegistry: BackupContributorRegistry,
    private val autoBackupPreferences: AutoBackupPreferences,
    private val autoBackupScheduler: AutoBackupScheduler,
    @param:ApplicationContext private val context: Context,
) : ViewModel() {

    private val _uiState = MutableStateFlow<BackupRestoreUiState>(BackupRestoreUiState.Idle)
    val uiState = _uiState.asStateFlow()

    val autoBackupState: StateFlow<AutoBackupUiState> = combine(
        autoBackupPreferences.isEnabled,
        autoBackupPreferences.shouldOverride,
        autoBackupPreferences.folderUri,
        passphraseStore.hasPassphrase,
        autoBackupPreferences.lastError,
    ) { isEnabled, shouldOverride, folderUri, hasPassword, lastError ->
        AutoBackupUiState(isEnabled, shouldOverride, folderUri, hasPassword, lastError)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AutoBackupUiState())

    suspend fun getStoredBackupPassword(): String? = passphraseStore.getPassphrase()

    fun retryAutomaticBackup() {
        autoBackupScheduler.retryBackup()
        _uiState.value = BackupRestoreUiState.Success("Automatic backup queued.")
    }

    fun exportData(uri: Uri, passphrase: String) {
        viewModelScope.launch {
            _uiState.value = BackupRestoreUiState.InProgress
            try {
                BackupCrypto.validatePassphrase(passphrase)
                val appVersionCode = context.packageManager
                    .getPackageInfo(context.packageName, 0)
                    .longVersionCode
                    .toInt()
                val result = withContext(Dispatchers.IO) {
                    val rawOutput = context.contentResolver.openOutputStream(uri)
                        ?: return@withContext AppResult.Failure(AppError.Parsing("Could not open the selected file."))
                    rawOutput.use { raw ->
                        backupEngine.export(
                            backupCrypto.encryptingStream(raw, passphrase),
                            contributorRegistry.all,
                            appVersionCode,
                        )
                    }
                }
                _uiState.value = when (result) {
                    is AppResult.Success -> BackupRestoreUiState.Success("Encrypted backup exported.")
                    is AppResult.Failure -> BackupRestoreUiState.Error("Export failed: " + friendlyError(result))
                }
            } catch (e: Exception) {
                _uiState.value = BackupRestoreUiState.Error("Export failed: " + friendlyThrowable(e))
            }
        }
    }

    fun importData(uri: Uri, passphrase: String) {
        viewModelScope.launch {
            _uiState.value = BackupRestoreUiState.InProgress
            try {
                val result = withContext(Dispatchers.IO) {
                    val rawInput = context.contentResolver.openInputStream(uri)
                        ?: return@withContext AppResult.Failure(AppError.Parsing("Could not read from the selected file."))
                    rawInput.use { raw ->
                        backupCrypto.decryptingOrPlain(raw, passphrase.ifBlank { null }).use { decoded ->
                            backupEngine.import(decoded, contributorRegistry.all)
                        }
                    }
                }
                _uiState.value = when (result) {
                    is AppResult.Success -> {
                        autoBackupScheduler.requestBackup()
                        BackupRestoreUiState.Success("Import successful. Petu data was replaced.")
                    }
                    is AppResult.Failure -> BackupRestoreUiState.Error("Import failed: " + friendlyError(result))
                }
            } catch (e: Exception) {
                _uiState.value = BackupRestoreUiState.Error("Import failed: " + friendlyThrowable(e))
            }
        }
    }

    fun saveAutoBackupPassword(passphrase: String) {
        viewModelScope.launch {
            try {
                BackupCrypto.validatePassphrase(passphrase)
                passphraseStore.setPassphrase(passphrase)
                _uiState.value = BackupRestoreUiState.Success("Backup password saved.")
            } catch (e: Exception) {
                _uiState.value = BackupRestoreUiState.Error(friendlyThrowable(e))
            }
        }
    }

    fun enableAutoBackup(passphrase: String) {
        viewModelScope.launch {
            try {
                if (passphrase.isNotBlank()) {
                    BackupCrypto.validatePassphrase(passphrase)
                    passphraseStore.setPassphrase(passphrase)
                }
                if (passphraseStore.getPassphrase().isNullOrBlank()) {
                    return@launch fail("Set a backup password first.")
                }
                autoBackupPreferences.setEnabled(true)
            } catch (e: Exception) {
                fail(friendlyThrowable(e))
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
        viewModelScope.launch {
            autoBackupPreferences.setFolderUri(uri.toString())
            autoBackupScheduler.requestBackup()
        }
    }

    private fun fail(message: String) {
        _uiState.value = BackupRestoreUiState.Error(message)
    }

    private fun friendlyError(result: AppResult.Failure): String {
        val cause = (result.error as? AppError.Unexpected)?.cause
        return if (cause != null) friendlyThrowable(cause) else result.error.toString()
    }

    private fun friendlyThrowable(error: Throwable?): String {
        val text = buildString {
            append(error?.javaClass?.name.orEmpty())
            append(' ')
            append(error?.message.orEmpty())
            append(' ')
            append(error?.cause?.javaClass?.name.orEmpty())
            append(' ')
            append(error?.cause?.message.orEmpty())
        }.lowercase()
        return when {
            "backup password" in text -> error?.message ?: "Enter the backup password."
            "aeadbadtagexception" in text || "tag mismatch" in text || "mac check" in text ->
                "Wrong backup password or corrupted encrypted backup."
            error?.message?.isNotBlank() == true -> error.message!!
            else -> "Something went wrong."
        }
    }
}
