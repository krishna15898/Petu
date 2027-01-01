package com.mrperfectlyfine.petu.ui.settings

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mrperfectlyfine.petu.core.backup.AutoBackupPreferences
import com.mrperfectlyfine.petu.core.backup.AutoBackupScheduler
import com.mrperfectlyfine.petu.core.backup.BackupContributorRegistry
import com.mrperfectlyfine.petu.core.backup.BackupCrypto
import com.mrperfectlyfine.petu.core.backup.BackupEngine
import com.mrperfectlyfine.petu.core.backup.BackupPassphraseStore
import com.mrperfectlyfine.petu.core.backup.BackupStateException
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.backup.selectBackupFolder
import com.mrperfectlyfine.petu.core.common.AppError
import com.mrperfectlyfine.petu.core.common.AppResult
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
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.NonCancellable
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
    val folderUri: String? = null,
    val hasPassword: Boolean = false,
    val lastError: String? = null,
)

data class BackupImportConfirmation(val encrypted: Boolean)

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

    // URI, command tickets and secrets stay only in this retained ViewModel.
    private data class DocumentOperation(val password: String, val generation: Long)
    private data class ImportOperation(val uri: Uri, val generation: Long, val encrypted: Boolean)
    private class ImportProbe
    private var pendingExport: DocumentOperation? = null
    private var pendingImportGeneration: Long? = null
    private var pendingImport: ImportOperation? = null
    private var pendingImportProbe: ImportProbe? = null
    private val _importConfirmation = MutableStateFlow<BackupImportConfirmation?>(null)
    val importConfirmation = _importConfirmation.asStateFlow()
    private val _passwordDraft = MutableStateFlow("")
    val passwordDraft = _passwordDraft.asStateFlow()

    fun onPasswordChanged(value: String) { _passwordDraft.value = value }
    fun clearPasswordDraft() { _passwordDraft.value = "" }

    fun prepareExport(password: String): Boolean {
        pendingExport = prepareDocumentOperation(password) ?: return false
        clearPasswordDraft()
        return true
    }

    fun prepareImport(): Boolean = try {
        if (_uiState.value is BackupRestoreUiState.InProgress || hasPendingImport()) false else {
            val generation = backupStateGate.captureCommandGeneration()
            cancelImport()
            pendingImportGeneration = generation
            true
        }
    } catch (blocked: BackupStateException) {
        fail(friendlyThrowable(blocked))
        false
    }

    fun onExportDocumentSelected(uri: Uri?) {
        val operation = pendingExport
        pendingExport = null
        if (uri == null) return
        if (operation == null) return fail("Export was interrupted. Start Export again and enter its password.")
        exportData(uri, operation.password, operation.generation)
    }

    fun onImportDocumentSelected(uri: Uri?) {
        val generation = pendingImportGeneration
        pendingImportGeneration = null
        if (uri == null) return cancelImport()
        if (generation == null) {
            if (!hasPendingImport()) fail("Import was interrupted. Start Import again and choose the file.")
            return
        }
        val probe = ImportProbe().also { pendingImportProbe = it }
        _uiState.value = BackupRestoreUiState.InProgress
        viewModelScope.launch {
            try {
                val encrypted = withContext(Dispatchers.IO) {
                    backupStateGate.withStableState(generation) { }
                    val input = context.contentResolver.openInputStream(uri)
                        ?: throw IllegalArgumentException("Couldn't read the selected backup file. Choose it again.")
                    val detected = input.use(backupCrypto::isEncryptedBackup)
                    backupStateGate.withStableState(generation) { detected }
                }
                if (pendingImportProbe !== probe) return@launch
                pendingImportProbe = null
                pendingImport = ImportOperation(uri, generation, encrypted)
                _importConfirmation.value = BackupImportConfirmation(encrypted)
                _uiState.value = BackupRestoreUiState.Idle
            } catch (cancelled: CancellationException) {
                if (pendingImportProbe === probe) cancelImport()
                throw cancelled
            } catch (error: Exception) {
                if (pendingImportProbe !== probe) return@launch
                cancelImport()
                fail(if (error is BackupStateException) friendlyThrowable(error)
                    else "Couldn't read the selected backup file. Choose it again.")
            }
        }
    }

    fun hasPendingImport(): Boolean = pendingImportGeneration != null || pendingImport != null || pendingImportProbe != null

    /** A saved nonsecret screen flag must not revive a lost process-local ticket. */
    fun onImportFlowRestored(): Boolean {
        if (hasPendingImport() || _uiState.value is BackupRestoreUiState.InProgress) return true
        fail("Import was interrupted. Start Import again and choose the file.")
        return false
    }

    fun cancelImport() {
        if (pendingImportProbe != null) _uiState.value = BackupRestoreUiState.Idle
        pendingImportProbe = null
        pendingImportGeneration = null
        pendingImport = null
        _importConfirmation.value = null
        clearPasswordDraft()
    }

    fun confirmImport(): Boolean {
        val operation = pendingImport ?: return false
        if (_uiState.value is BackupRestoreUiState.InProgress) return false
        val password = if (operation.encrypted) passwordDraft.value else null
        if (password != null) {
            try { BackupCrypto.validatePassphrase(password) } catch (error: IllegalArgumentException) {
                fail(friendlyThrowable(error))
                return false
            }
        }
        cancelImport()
        importData(operation.uri, password, operation.generation)
        return true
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
        autoBackupPreferences.folderUri,
        passphraseStore.hasPassphrase,
        autoBackupPreferences.lastError,
    ) { isEnabled, folderUri, hasPassword, lastError ->
        AutoBackupUiState(isEnabled, folderUri, hasPassword, lastError)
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

    private fun importData(uri: Uri, passphrase: String?, generation: Long) {
        if (_uiState.value is BackupRestoreUiState.InProgress) return
        _uiState.value = BackupRestoreUiState.InProgress
        viewModelScope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    val rawInput = context.contentResolver.openInputStream(uri)
                        ?: return@withContext AppResult.Failure(AppError.Parsing("Could not read from the selected file."))
                    rawInput.use { raw ->
                        backupCrypto.decryptingOrPlain(raw, passphrase).use { decoded ->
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
                if (passphrase.isNotEmpty()) {
                    BackupCrypto.validatePassphrase(passphrase)
                    passphraseStore.setPassphrase(passphrase)
                }
                if (passphraseStore.getPassphrase().isNullOrEmpty()) {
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

    fun onFolderSelected(uri: Uri) {
        viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                // Finish the confirmed selection even if navigation clears this ViewModel.
                // This covers the wait for an active export and the follow-up scheduling.
                withContext(NonCancellable) {
                    autoBackupPreferences.selectBackupFolder(context.contentResolver, uri)
                    autoBackupScheduler.requestBackup()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: SecurityException) {
                fail("Couldn't keep access to that backup folder. Choose it again.")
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
