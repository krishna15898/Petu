package com.example.petu.ui.settings

import android.app.Activity
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.petu.domain.repository.UserPreferences
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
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
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = { TopAppBar(title = { Text("Backup & Restore") }, navigationIcon = { IconButton(onClick = onNavigateBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Go back") }}) }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
        ) {
            Text("Automatic Backups", style = MaterialTheme.typography.titleMedium)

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

                Spacer(Modifier.height(16.dp))

                // Show the folder selection button and warning message
                Button(
                    onClick = { folderPickerLauncher.launch(null) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (prefs.backupFolderUri == null) "Select Backup Folder" else "Change Backup Folder")
                }

                if (prefs.backupFolderUri == null) {
                    Text(
                        "No folder selected. Auto-backups are currently disabled.",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 24.dp))

            Text("Manual Actions", style = MaterialTheme.typography.titleMedium)

            if (uiState is ExportImportUiState.InProgress) {
                CircularProgressIndicator()
                Spacer(Modifier.height(8.dp))
                Text("Processing...")
            } else {
                Spacer(Modifier.height(8.dp))
                Button(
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
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Export Data")
                }
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = { showImportConfirmDialog = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Import Data")
                }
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
        Text(text, modifier = Modifier.weight(1f))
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