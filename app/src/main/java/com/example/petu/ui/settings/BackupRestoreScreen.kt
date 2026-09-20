package com.example.petu.ui.settings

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

@Composable
fun BackupRestoreScreen(
    onNavigateBack: () -> Unit,
    viewModel: BackupRestoreViewModel = hiltViewModel(),
) {
    val autoBackupState by viewModel.autoBackupState.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var backupPassword by rememberSaveable { mutableStateOf("") }
    var showAutoBackupDialog by remember { mutableStateOf(false) }
    var showOverrideDialog by remember { mutableStateOf(false) }
    var showImportConfirmDialog by remember { mutableStateOf(false) }

    val canUseTypedPassword = backupPassword.length >= BackupCrypto.MIN_PASSWORD_LENGTH
    val canEnableAuto = autoBackupState.hasPassword || canUseTypedPassword

    val folderPickerLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let(viewModel::onFolderSelected)
    }

    LaunchedEffect(uiState) {
        when (val state = uiState) {
            is BackupRestoreUiState.Success -> scope.launch {
                snackbarHostState.showSnackbar(state.message)
                viewModel.resetState()
            }
            is BackupRestoreUiState.Error -> scope.launch {
                snackbarHostState.showSnackbar(state.message, withDismissAction = true)
                viewModel.resetState()
            }
            else -> Unit
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.data?.let { viewModel.exportData(it, backupPassword) }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.data?.let { viewModel.importData(it, backupPassword) }
        }
    }

    if (showAutoBackupDialog) {
        ConfirmationDialog(
            title = "Disable Automatic Backups?",
            text = "If you delete the app without another backup, local data can be lost. Disable automatic backups?",
            onConfirm = {
                viewModel.onAutoBackupToggled(false)
                showAutoBackupDialog = false
            },
            onDismiss = { showAutoBackupDialog = false },
        )
    }
    if (showOverrideDialog) {
        ConfirmationDialog(
            title = "Disable Override?",
            text = "Every backup will create a separate encrypted file and may use more storage. Continue?",
            onConfirm = {
                viewModel.onOverrideToggled(false)
                showOverrideDialog = false
            },
            onDismiss = { showOverrideDialog = false },
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(padding).padding(horizontal = 18.dp).padding(top = 14.dp, bottom = 16.dp),
        ) {
            PetuTopBar(title = "Backup & Restore", onNavigateBack = onNavigateBack)
            Spacer(Modifier.height(12.dp))

            SectionLabel(text = "Backup password", modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp))
            PetuOutlineCard(Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = backupPassword,
                    onValueChange = { backupPassword = it.take(256) },
                    label = { Text("Password") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    supportingText = {
                        Text("At least ${BackupCrypto.MIN_PASSWORD_LENGTH} characters. Needed to open new .petu backups on another device.")
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    "Petu never puts this password inside the backup. Keep it somewhere safe. Historical plaintext ZIP/JSON backups can still be imported with this field blank.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
                PetuOutlinedPillButton(
                    text = if (autoBackupState.hasPassword) "Update automatic-backup password" else "Save for automatic backups",
                    onClick = { viewModel.saveAutoBackupPassword(backupPassword) },
                    enabled = canUseTypedPassword,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                )
                if (autoBackupState.hasPassword) {
                    Text(
                        "An automatic-backup password is securely stored on this device.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
            SectionLabel(text = "Automatic backups", modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp))
            PetuOutlineCard(Modifier.fillMaxWidth()) {
                SettingRow(
                    text = "Enable automatic backups",
                    checked = autoBackupState.isEnabled,
                    onCheckedChange = { checked ->
                        if (checked) {
                            if (canEnableAuto) {
                                viewModel.enableAutoBackup(backupPassword)
                                folderPickerLauncher.launch(null)
                            } else {
                                viewModel.enableAutoBackup("")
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
                        onCheckedChange = { checked ->
                            if (checked) viewModel.onOverrideToggled(true) else showOverrideDialog = true
                        },
                    )
                }
            }

            if (autoBackupState.isEnabled) {
                Spacer(Modifier.height(12.dp))
                PetuOutlinedPillButton(
                    text = if (autoBackupState.folderUri == null) "Select backup folder" else "Change backup folder",
                    onClick = { folderPickerLauncher.launch(null) },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (autoBackupState.folderUri == null) {
                    Text(
                        "No folder selected. Auto-backups cannot run yet.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(top = 8.dp, start = 4.dp),
                    )
                }
            }

            Spacer(Modifier.height(24.dp))
            SectionLabel(text = "Manual actions", modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp))

            if (uiState is BackupRestoreUiState.InProgress) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
                    CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("Processing…", style = MaterialTheme.typography.bodyMedium, color = PetuInk)
                }
            } else {
                PetuPillButton(
                    text = "Export encrypted data",
                    enabled = canUseTypedPassword,
                    onClick = {
                        val fileName = "petu_backup_${SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())}.petu"
                        exportLauncher.launch(
                            Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                                addCategory(Intent.CATEGORY_OPENABLE)
                                type = "application/octet-stream"
                                putExtra(Intent.EXTRA_TITLE, fileName)
                            },
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                PetuOutlinedPillButton(
                    text = "Import data",
                    onClick = { showImportConfirmDialog = true },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        if (showImportConfirmDialog) {
            AlertDialog(
                onDismissRequest = { showImportConfirmDialog = false },
                title = { Text("Confirm Import") },
                text = {
                    Text("This replaces current app data. Enter the password above for a .petu backup; leave it blank only for a historical plaintext backup.")
                },
                confirmButton = {
                    Button(onClick = {
                        showImportConfirmDialog = false
                        importLauncher.launch(
                            Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                                addCategory(Intent.CATEGORY_OPENABLE)
                                type = "*/*"
                            },
                        )
                    }) { Text("Continue & Overwrite") }
                },
                dismissButton = { TextButton(onClick = { showImportConfirmDialog = false }) { Text("Cancel") } },
            )
        }
    }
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
        confirmButton = { Button(onClick = onConfirm) { Text("Yes, I'm Sure") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
