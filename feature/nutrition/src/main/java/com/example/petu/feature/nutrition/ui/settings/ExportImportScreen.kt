package com.example.petu.feature.nutrition.ui.settings

import android.app.Activity
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.petu.core.designsystem.components.PetuOutlineCard
import com.example.petu.core.designsystem.components.PetuOutlinedPillButton
import com.example.petu.core.designsystem.components.PetuPillButton
import com.example.petu.core.designsystem.components.PetuTopBar
import com.example.petu.core.designsystem.components.SectionLabel
import com.example.petu.core.designsystem.theme.PetuInk
import com.example.petu.feature.nutrition.domain.repository.UserPreferences
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ExportImportScreen(
    onNavigateBack: () -> Unit,
    viewModel: ExportImportViewModel = hiltViewModel()
) {
    val prefs by viewModel.userPreferences.collectAsState(
        initial = UserPreferences("", false, true, null)
    )
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    // States for confirmation dialogs
    var showAutoBackupDialog by remember { mutableStateOf(false) }
    var showOverrideDialog by remember { mutableStateOf(false) }

    // This launcher prompts the user to select a backup directory
    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        uri?.let { viewModel.onFolderSelected(it) }
    }

    LaunchedEffect(uiState) {
        when (val state = uiState) {
            is ExportImportUiState.Success -> {
                scope.launch {
                    snackbarHostState.showSnackbar(state.message)
                    viewModel.resetState()
                }
            }
            is ExportImportUiState.Error -> {
                scope.launch {
                    snackbarHostState.showSnackbar(state.message, withDismissAction = true)
                    viewModel.resetState()
                }
            }
            else -> {}
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.data?.let { uri ->
                viewModel.exportData(uri)
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            result.data?.data?.let { uri ->
                viewModel.importData(uri)
            }
        }
    }

    var showImportConfirmDialog by remember { mutableStateOf(false) }

    if (showAutoBackupDialog) {
        ConfirmationDialog(
            title = "Disable Automatic Backups?",
            text = "Petu doesn't keep your data on a cloud. If you delete the app without a backup, all your data will be lost. Are you sure?",
            onConfirm = {
                viewModel.onAutoBackupToggled(false)
                showAutoBackupDialog = false
            },
            onDismiss = { showAutoBackupDialog = false }
        )
    }

    if (showOverrideDialog) {
        ConfirmationDialog(
            title = "Disable Override?",
            text = "Every backup will create a new, separate file, which may use a lot of storage. Are you sure?",
            onConfirm = {
                viewModel.onOverrideToggled(false)
                showOverrideDialog = false
            },
            onDismiss = { showOverrideDialog = false }
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 18.dp)
                .padding(top = 14.dp, bottom = 16.dp),
        ) {
            PetuTopBar(title = "Backup & Restore", onNavigateBack = onNavigateBack)

            Spacer(modifier = Modifier.height(12.dp))

            SectionLabel(text = "Automatic backups", modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp))

            PetuOutlineCard(modifier = Modifier.fillMaxWidth()) {
                SettingRow(
                    text = "Enable automatic backups",
                    checked = prefs.isAutoBackupEnabled,
                    onCheckedChange = { isChecked ->
                        if (isChecked) {
                            // When the user turns the toggle ON, immediately prompt them to pick a folder.
                            folderPickerLauncher.launch(null)
                            viewModel.onAutoBackupToggled(true)
                        } else {
                            // If they turn it OFF, show the warning dialog.
                            showAutoBackupDialog = true
                        }
                    }
                )

                // Show the override toggle only if auto-backup is enabled
                if (prefs.isAutoBackupEnabled) {
                    SettingRow(
                        text = "Override existing backup file",
                        checked = prefs.shouldOverrideBackup,
                        onCheckedChange = { isChecked ->
                            if (isChecked) {
                                viewModel.onOverrideToggled(true)
                            } else {
                                showOverrideDialog = true
                            }
                        }
                    )
                }
            }

            if (prefs.isAutoBackupEnabled) {
                Spacer(Modifier.height(12.dp))

                PetuOutlinedPillButton(
                    text = if (prefs.backupFolderUri == null) "Select backup folder" else "Change backup folder",
                    onClick = { folderPickerLauncher.launch(null) },
                    modifier = Modifier.fillMaxWidth(),
                )

                if (prefs.backupFolderUri == null) {
                    Text(
                        "No folder selected. Auto-backups are currently disabled.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(top = 8.dp, start = 4.dp)
                    )
                }
            }

            Spacer(Modifier.height(24.dp))

            SectionLabel(text = "Manual actions", modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp))

            if (uiState is ExportImportUiState.InProgress) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(10.dp))
                    Text("Processing…", style = MaterialTheme.typography.bodyMedium, color = PetuInk)
                }
            } else {
                PetuPillButton(
                    text = "Export data",
                    onClick = {
                        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                        val fileName = "petu_backup_${sdf.format(Date())}.json"
                        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                            addCategory(Intent.CATEGORY_OPENABLE)
                            type = "application/json"
                            putExtra(Intent.EXTRA_TITLE, fileName)
                        }
                        exportLauncher.launch(intent)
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
                // Reverted dialog text to warn about overwriting
                text = { Text("This will overwrite all existing app data. This action cannot be undone. Are you sure you want to continue?") },
                confirmButton = {
                    Button(
                        onClick = {
                            showImportConfirmDialog = false
                            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                                addCategory(Intent.CATEGORY_OPENABLE)
                                type = "*/*"
                            }
                            importLauncher.launch(intent)
                        }
                    ) {
                        Text("Continue & Overwrite")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showImportConfirmDialog = false }) {
                        Text("Cancel")
                    }
                }
            )
        }
    }
}

@Composable
private fun SettingRow(text: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit, enabled: Boolean = true) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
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
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
