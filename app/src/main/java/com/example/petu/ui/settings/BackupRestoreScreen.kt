package com.example.petu.ui.settings

import com.example.petu.core.designsystem.components.PetuActionButton
import com.example.petu.core.designsystem.components.PetuActionStyle

import android.app.Activity
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.petu.core.backup.BackupCrypto
import com.example.petu.core.designsystem.components.PetuOutlineCard
import com.example.petu.core.designsystem.components.PetuOutlinedPillButton
import com.example.petu.core.designsystem.components.PetuPillButton
import com.example.petu.core.designsystem.components.PetuTopBar
import com.example.petu.core.designsystem.components.SectionLabel
import com.example.petu.core.designsystem.theme.PetuInk
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

private enum class PasswordRequest {
    ENABLE_AUTOMATIC,
    EXPORT_NEW,
}

@Composable
fun BackupRestoreScreen(
    onNavigateBack: () -> Unit,
    onDataReplaced: (String) -> Unit = {},
    viewModel: BackupRestoreViewModel = hiltViewModel(),
) {
    val autoBackupState by viewModel.autoBackupState.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val passwordDraft by viewModel.passwordDraft.collectAsStateWithLifecycle()
    val importConfirmation by viewModel.importConfirmation.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var passwordRequest by rememberSaveable { mutableStateOf<PasswordRequest?>(null) }
    var showAutoBackupDialog by rememberSaveable { mutableStateOf(false) }
    var showOverrideDialog by rememberSaveable { mutableStateOf(false) }
    var importFlowActive by rememberSaveable { mutableStateOf(false) }
    var showExportPasswordChoice by rememberSaveable { mutableStateOf(false) }

    val busy = uiState is BackupRestoreUiState.InProgress

    LaunchedEffect(Unit) {
        if (importFlowActive && !viewModel.onImportFlowRestored()) importFlowActive = false
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let(viewModel::onFolderSelected)
    }

    LaunchedEffect(uiState) {
        when (val state = uiState) {
            is BackupRestoreUiState.Success -> {
                // Clear InProgress immediately. Snackbar display is intentionally
                // detached from this effect because showSnackbar suspends for its
                // visible duration; waiting for it used to leave "Processing…" stuck
                // on screen after import/export had already completed.
                viewModel.resetState()
                importFlowActive = viewModel.hasPendingImport()
                if (state.dataReplaced) onDataReplaced(state.message)
                else scope.launch { snackbarHostState.showSnackbar(state.message) }
            }
            is BackupRestoreUiState.Error -> {
                viewModel.resetState()
                importFlowActive = viewModel.hasPendingImport()
                scope.launch { snackbarHostState.showSnackbar(state.message, withDismissAction = true) }
            }
            else -> Unit
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        viewModel.onExportDocumentSelected(result.data?.data.takeIf { result.resultCode == Activity.RESULT_OK })
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data.takeIf { result.resultCode == Activity.RESULT_OK }
        if (uri == null) importFlowActive = false
        viewModel.onImportDocumentSelected(uri)
    }

    if (showAutoBackupDialog) {
        ConfirmationDialog(
            title = "Disable automatic backups?",
            text = "If you delete Petu without another backup, local data can be lost.",
            onConfirm = {
                viewModel.onAutoBackupToggled(false)
                showAutoBackupDialog = false
            },
            onDismiss = { showAutoBackupDialog = false },
        )
    }

    if (showOverrideDialog) {
        ConfirmationDialog(
            title = "Keep separate backup files?",
            text = "Petu will keep each automatic backup as a separate file.",
            onConfirm = {
                viewModel.onOverrideToggled(false)
                showOverrideDialog = false
            },
            onDismiss = { showOverrideDialog = false },
        )
    }

    passwordRequest?.let { request ->
        PasswordEntryDialog(
            password = passwordDraft,
            onPasswordChanged = viewModel::onPasswordChanged,
            title = when (request) {
                PasswordRequest.ENABLE_AUTOMATIC -> "Set backup password"
                PasswordRequest.EXPORT_NEW -> "Use a new export password"
            },
            confirmLabel = when (request) {
                PasswordRequest.EXPORT_NEW -> "Continue"
                PasswordRequest.ENABLE_AUTOMATIC -> "Save password"
            },
            onConfirm = { password ->
                when (request) {
                    PasswordRequest.ENABLE_AUTOMATIC -> {
                        viewModel.enableAutoBackup(password)
                        folderPickerLauncher.launch(null)
                    }
                    PasswordRequest.EXPORT_NEW -> {
                        if (!viewModel.prepareExport(password)) return@PasswordEntryDialog
                        val fileName = "petu_backup_" + SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date()) + ".petu"
                        exportLauncher.launch(
                            Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                                addCategory(Intent.CATEGORY_OPENABLE)
                                type = "application/octet-stream"
                                putExtra(Intent.EXTRA_TITLE, fileName)
                            },
                        )
                    }
                }
                passwordRequest = null
                viewModel.clearPasswordDraft()
            },
            onDismiss = { passwordRequest = null; viewModel.clearPasswordDraft() },
        )
    }

    if (showExportPasswordChoice) {
        AlertDialog(
            onDismissRequest = { showExportPasswordChoice = false },
            title = { Text("Export encrypted backup") },
            text = { Text("Use the password already saved for automatic backups, or protect this export with a different password.") },
            confirmButton = {
                PetuActionButton(
                    onClick = {
                        showExportPasswordChoice = false
                        scope.launch {
                            val saved = viewModel.getStoredBackupPassword()
                            if (!saved.isNullOrBlank()) {
                                if (!viewModel.prepareExport(saved)) return@launch
                                val fileName = "petu_backup_" + SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date()) + ".petu"
                                exportLauncher.launch(
                                    Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                                        addCategory(Intent.CATEGORY_OPENABLE)
                                        type = "application/octet-stream"
                                        putExtra(Intent.EXTRA_TITLE, fileName)
                                    },
                                )
                            } else {
                                viewModel.clearPasswordDraft()
                                passwordRequest = PasswordRequest.EXPORT_NEW
                            }
                        }
                    }, style = PetuActionStyle.Primary) { Text("Use saved password") }
            },
            dismissButton = {
                PetuActionButton(
                    onClick = {
                        showExportPasswordChoice = false
                        viewModel.clearPasswordDraft()
                        passwordRequest = PasswordRequest.EXPORT_NEW
                    },) { Text("Use new password") }
            },
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState())
                .padding(padding).padding(horizontal = 18.dp).padding(top = 14.dp, bottom = 16.dp),
        ) {
            PetuTopBar(title = "Backup & Restore", onNavigateBack = onNavigateBack)
            Spacer(Modifier.height(12.dp))

            SectionLabel(text = "Automatic backups", modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp))
            PetuOutlineCard(Modifier.fillMaxWidth()) {
                SettingRow(
                    text = "Enable automatic backups",
                    checked = autoBackupState.isEnabled,
                    enabled = !busy,
                    onCheckedChange = { checked ->
                        if (checked) {
                            if (autoBackupState.hasPassword) {
                                viewModel.enableAutoBackup("")
                                folderPickerLauncher.launch(null)
                            } else {
                                viewModel.clearPasswordDraft()
                                passwordRequest = PasswordRequest.ENABLE_AUTOMATIC
                            }
                        } else {
                            showAutoBackupDialog = true
                        }
                    },
                )
                if (autoBackupState.isEnabled) {
                    SettingRow(
                        text = "Override existing backup file",
                        checked = autoBackupState.shouldOverride,
                        enabled = !busy,
                        onCheckedChange = { checked ->
                            if (checked) viewModel.onOverrideToggled(true) else showOverrideDialog = true
                        },
                    )
                }
            }

            if (autoBackupState.isEnabled) {
                autoBackupState.lastError?.let { error ->
                    PetuOutlineCard(Modifier.fillMaxWidth().padding(top = 12.dp)) {
                        Text("Last automatic backup failed", color = MaterialTheme.colorScheme.error)
                        Text(error, style = MaterialTheme.typography.bodySmall)
                        PetuOutlinedPillButton(text = "Retry backup", onClick = viewModel::retryAutomaticBackup, enabled = !busy)
                    }
                }
                Spacer(Modifier.height(12.dp))
                PetuOutlinedPillButton(
                    text = if (autoBackupState.folderUri == null) "Select backup folder" else "Change backup folder",
                    onClick = { folderPickerLauncher.launch(null) },
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (autoBackupState.folderUri == null) {
                    Text(
                        "Choose a folder before automatic backups can run.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(top = 8.dp, start = 4.dp),
                    )
                }
            }

            Spacer(Modifier.height(24.dp))
            SectionLabel(text = "Manual actions", modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp))

            if (busy) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("Processing…", style = MaterialTheme.typography.bodyMedium, color = PetuInk)
                }
            } else {
                PetuPillButton(
                    text = "Export encrypted data",
                    onClick = {
                        viewModel.clearPasswordDraft()
                        if (autoBackupState.hasPassword) showExportPasswordChoice = true
                        else passwordRequest = PasswordRequest.EXPORT_NEW
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                PetuOutlinedPillButton(
                    text = "Import data",
                    onClick = {
                        if (viewModel.prepareImport()) {
                            importFlowActive = true
                            importLauncher.launch(
                                Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                                    addCategory(Intent.CATEGORY_OPENABLE)
                                    type = "*/*"
                                },
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        importConfirmation?.let { confirmation ->
            val passwordValid = !confirmation.encrypted || passwordDraft.length >= BackupCrypto.MIN_PASSWORD_LENGTH
            AlertDialog(
                onDismissRequest = { viewModel.cancelImport(); importFlowActive = false },
                title = { Text("Import backup?") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(if (confirmation.encrypted) "This replaces current Petu data. Enter the backup password."
                            else "This replaces current Petu data.")
                        if (confirmation.encrypted) OutlinedTextField(
                            value = passwordDraft,
                            onValueChange = viewModel::onPasswordChanged,
                            label = { Text("Backup password") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            supportingText = {
                                Text(
                                    "Use at least " + BackupCrypto.MIN_PASSWORD_LENGTH +
                                        " characters.",
                                )
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                },
                confirmButton = {
                    PetuActionButton(
                        enabled = passwordValid && !busy,
                        onClick = {
                            if (viewModel.confirmImport()) importFlowActive = false
                        }, style = PetuActionStyle.Primary) { Text("Import and replace") }
                },
                dismissButton = { PetuActionButton(onClick = { viewModel.cancelImport(); importFlowActive = false }) { Text("Cancel") } },
            )
        }
    }
}

@Composable
private fun PasswordEntryDialog(
    password: String,
    onPasswordChanged: (String) -> Unit,
    title: String,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val valid = password.length >= BackupCrypto.MIN_PASSWORD_LENGTH

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = password,
                onValueChange = onPasswordChanged,
                label = { Text("Backup password") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                supportingText = { Text("At least " + BackupCrypto.MIN_PASSWORD_LENGTH + " characters.") },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            PetuActionButton(enabled = valid, onClick = { onConfirm(password) }, style = PetuActionStyle.Primary) { Text(confirmLabel) }
        },
        dismissButton = { PetuActionButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun SettingRow(text: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, enabled: Boolean = true) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text, style = MaterialTheme.typography.bodyLarge, color = PetuInk, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

@Composable
private fun ConfirmationDialog(title: String, text: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { PetuActionButton(onClick = onConfirm, style = PetuActionStyle.Primary) { Text("Confirm") } },
        dismissButton = { PetuActionButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
