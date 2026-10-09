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
import com.example.petu.core.backup.BackupStateException
import com.example.petu.core.backup.BackupStateGate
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface BackupRestoreUiState {
    data object Idle : BackupRestoreUiState
    data object InProgress : BackupRestoreUiState
    data class Success(val message: String, val dataReplaced: Boolean = false) : BackupRestoreUiState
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
    private val backupStateGate: BackupStateGate,
    @param:ApplicationContext private val context: Context,
) : ViewModel() {

    private val _uiState = MutableStateFlow<BackupRestoreUiState>(BackupRestoreUiState.Idle)
    val uiState = _uiState.asStateFlow()

    // Keep secrets only in the retained ViewModel. Activity rotation must not
    // drop a picker password, and process recreation must ask for it again.
    private data class DocumentOperation(val password: String, val generation: Long)
    private var pendingExport: DocumentOperation? = null
    private var pendingImport: DocumentOperation? = null
    private val _passwordDraft = MutableStateFlow("")
    val passwordDraft = _passwordDraft.asStateFlow()

    fun onPasswordChanged(value: String) { _passwordDraft.value = value.take(256) }
    fun clearPasswordDraft() { _passwordDraft.value = "" }

    fun prepareExport(password: String): Boolean {
        pendingExport = prepareDocumentOperation(password) ?: return false
        clearPasswordDraft()
        return true
    }

    fun prepareImport(password: String): Boolean {
        pendingImport = prepareDocumentOperation(password) ?: return false
        clearPasswordDraft()
        return true
    }

    fun onExportDocumentSelected(uri: Uri?) {
        val operation = pendingExport
        pendingExport = null
        if (uri == null) return
        if (operation == null) return fail("Export was interrupted. Start Export again and enter its password.")
        exportData(uri, operation.password, operation.generation)
    }

    fun onImportDocumentSelected(uri: Uri?) {
        val operation = pendingImport
        pendingImport = null
        if (uri == null) return
        if (operation == null) return fail("Import was interrupted. Start Import again and enter its password.")
        importData(uri, operation.password, operation.generation)
    }

    private fun prepareDocumentOperation(password: String): DocumentOperation? = try {
        BackupCrypto.validatePassphrase(password)
        DocumentOperation(password, backupStateGate.captureCommandGeneration())
    } catch (error: Exception) {
        fail(friendlyThrowable(error))
        null
    }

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
        try {
            val generation = backupStateGate.captureCommandGeneration()
            autoBackupScheduler.retryBackup(expectedGeneration = generation)
            _uiState.value = BackupRestoreUiState.Success("Automatic backup queued.")
        } catch (blocked: BackupStateException) {
            fail(friendlyThrowable(blocked))
        }
    }

    private fun exportData(uri: Uri, passphrase: String, generation: Long) {
        if (_uiState.value is BackupRestoreUiState.InProgress) return
        _uiState.value = BackupRestoreUiState.InProgress
        viewModelScope.launch {
            try {
                BackupCrypto.validatePassphrase(passphrase)
                val appVersionCode = context.packageManager
                    .getPackageInfo(context.packageName, 0)
                    .longVersionCode
                    .toInt()
                val result = withContext(Dispatchers.IO) {
                    backupEngine.export(
                        destination = {
                            val raw = context.contentResolver.openOutputStream(uri)
                                ?: throw IllegalArgumentException("Could not open the selected file.")
                            try {
                                backupCrypto.encryptingStream(raw, passphrase)
                            } catch (failure: Exception) {
                                raw.close()
                                throw failure
                            }
                        },
                        contributors = contributorRegistry.all,
                        appVersionCode = appVersionCode,
                        expectedGeneration = generation,
                    )
                }
                _uiState.value = when (result) {
                    is AppResult.Success -> BackupRestoreUiState.Success("Encrypted backup exported.")
                    is AppResult.Failure -> BackupRestoreUiState.Error("Export failed: " + friendlyError(result))
                }
            } catch (cancelled: CancellationException) {
                _uiState.value = BackupRestoreUiState.Idle
                throw cancelled
            } catch (e: Exception) {
                _uiState.value = BackupRestoreUiState.Error("Export failed: " + friendlyThrowable(e))
            }
        }
    }

    private fun importData(uri: Uri, passphrase: String, generation: Long) {
        if (_uiState.value is BackupRestoreUiState.InProgress) return
        _uiState.value = BackupRestoreUiState.InProgress
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    val rawInput = context.contentResolver.openInputStream(uri)
                        ?: return@withContext AppResult.Failure(AppError.Parsing("Could not read from the selected file."))
                    rawInput.use { raw ->
                        backupCrypto.decryptingOrPlain(raw, passphrase.ifBlank { null }).use { decoded ->
                            backupEngine.import(decoded, contributorRegistry.all, expectedGeneration = generation)
                        }
                    }
                }
                _uiState.value = when (result) {
                    is AppResult.Success -> {
                        autoBackupScheduler.requestBackup()
                        BackupRestoreUiState.Success("Import successful. Petu data was replaced.", dataReplaced = true)
                    }
                    is AppResult.Failure -> BackupRestoreUiState.Error("Import failed: " + friendlyError(result))
                }
            } catch (cancelled: CancellationException) {
                _uiState.value = BackupRestoreUiState.Idle
                throw cancelled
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
            } catch (cancelled: CancellationException) {
                throw cancelled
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
            } catch (cancelled: CancellationException) {
                throw cancelled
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
        try {
            context.contentResolver.takePersistableUriPermission(uri, takeFlags)
        } catch (_: SecurityException) {
            return fail("Couldn't keep access to that backup folder. Choose it again.")
        }
        viewModelScope.launch {
            try {
                autoBackupPreferences.setFolderUri(uri.toString())
                autoBackupScheduler.requestBackup()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                fail("Couldn't save the backup folder. Please try again.")
            }
        }
    }

    private fun fail(message: String) {
        _uiState.value = BackupRestoreUiState.Error(message)
    }

    private fun friendlyError(result: AppResult.Failure): String {
        return when (val error = result.error) {
            is AppError.Unexpected -> friendlyThrowable(error.cause)
            is AppError.Parsing -> error.message ?: "The backup could not be read."
            else -> "The backup operation could not be completed. Please try again."
        }
    }

    private fun friendlyThrowable(error: Throwable?): String {
        if (error is BackupStateException) return error.message ?: "Wait for restore to finish."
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
