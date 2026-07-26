package com.example.petu.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.petu.core.designsystem.components.PetuListDivider
import com.example.petu.core.designsystem.components.PetuListRow
import com.example.petu.core.designsystem.components.PetuOutlineCard
import com.example.petu.core.designsystem.components.PetuTopBar
import com.example.petu.core.designsystem.theme.PetuInkMuted
import com.example.petu.core.miniapp.SettingsEntry
import com.example.petu.data.preferences.Theme

@Composable
fun SettingsScreen(
    onNavigateBack: () -> Unit,
    onNavigateToModelSelection: () -> Unit,
    onNavigateToAiProviderKeys: () -> Unit,
    onNavigateToBackupRestore: () -> Unit,
    miniAppSettingsEntries: List<SettingsEntry>,
    onNavigateToEntry: (Any) -> Unit,
    themeViewModel: ThemeViewModel = hiltViewModel(),
    settingsViewModel: SettingsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val themeUiState by themeViewModel.state.collectAsState()
    val currentTheme = themeUiState.theme
    var showThemeDialog by remember { mutableStateOf(false) }

    if (showThemeDialog) {
        ThemeSelectionDialog(
            currentTheme = currentTheme,
            onThemeSelected = {
                themeViewModel.setTheme(it)
                showThemeDialog = false
            },
            onDismiss = { showThemeDialog = false }
        )
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(horizontal = 18.dp)
                .padding(top = 14.dp, bottom = 16.dp),
        ) {
            PetuTopBar(title = "Settings", onNavigateBack = onNavigateBack)

            Spacer(modifier = Modifier.height(12.dp))

            PetuOutlineCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                PetuListRow(
                    title = "Theme",
                    subtitle = "Current: ${currentTheme.name.lowercase().replaceFirstChar { it.uppercase() }}",
                    onClick = { showThemeDialog = true },
                    trailing = { RowChevron() },
                )
                PetuListDivider()
                PetuListRow(
                    title = "AI Model Settings",
                    subtitle = "Choose between online and local models",
                    onClick = onNavigateToModelSelection,
                    trailing = { RowChevron() },
                )
                PetuListDivider()
                PetuListRow(
                    title = "AI Provider Keys",
                    subtitle = "Add your Gemini, OpenAI, Anthropic, or other API keys",
                    onClick = onNavigateToAiProviderKeys,
                    trailing = { RowChevron() },
                )
                miniAppSettingsEntries.forEach { entry ->
                    PetuListDivider()
                    PetuListRow(
                        title = entry.title,
                        subtitle = entry.subtitle ?: "",
                        onClick = { onNavigateToEntry(entry.route) },
                        trailing = { RowChevron() },
                    )
                }
                PetuListDivider()
                PetuListRow(
                    title = "Connect to Fitbit",
                    subtitle = "Automatically log your meals to your Fitbit account",
                    onClick = { settingsViewModel.connectFitbit(context) },
                    trailing = { RowChevron() },
                )
                PetuListDivider()
                PetuListRow(
                    title = "Backup & Restore",
                    subtitle = "Save a backup or restore from a file",
                    onClick = onNavigateToBackupRestore,
                    trailing = { RowChevron() },
                )
            }
        }
    }
}

@Composable
private fun RowChevron() {
    Text(text = "›", fontSize = 18.sp, color = PetuInkMuted)
}

@Composable
private fun ThemeSelectionDialog(
    currentTheme: Theme,
    onThemeSelected: (Theme) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose Theme") },
        text = {
            Column(Modifier.fillMaxWidth()) {
                Theme.entries.forEach { theme ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onThemeSelected(theme) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = currentTheme == theme,
                            onClick = { onThemeSelected(theme) }
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(theme.name.lowercase().replaceFirstChar { it.uppercase() })
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
