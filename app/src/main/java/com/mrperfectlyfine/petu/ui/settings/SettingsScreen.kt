package com.mrperfectlyfine.petu.ui.settings

import com.mrperfectlyfine.petu.core.designsystem.components.PetuActionButton

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mrperfectlyfine.petu.core.designsystem.components.*
import com.mrperfectlyfine.petu.core.designsystem.theme.AccentColor
import com.mrperfectlyfine.petu.core.designsystem.theme.PetuInk
import com.mrperfectlyfine.petu.core.designsystem.theme.PetuInkMuted
import com.mrperfectlyfine.petu.core.miniapp.SettingsEntry
import com.mrperfectlyfine.petu.ui.profile.ProfileSummaryViewModel

@Composable
fun SettingsScreen(
    onNavigateBack: () -> Unit,
    onNavigateToModelSelection: () -> Unit,
    onNavigateToAiProviderKeys: () -> Unit,
    onNavigateToAiPrompts: () -> Unit,
    onNavigateToBackupRestore: () -> Unit,
    onNavigateToPeople: () -> Unit,
    miniAppSettingsEntries: List<SettingsEntry>,
    onNavigateToEntry: (Any) -> Unit,
    onNavigateToProfile: () -> Unit,
    onNavigateToAboutUs: () -> Unit,
    onNavigateToWalkthrough: () -> Unit,
    themeViewModel: ThemeViewModel = hiltViewModel(),
    profileViewModel: ProfileSummaryViewModel = hiltViewModel(),
) {
    val themeUiState by themeViewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val currentAccent = themeUiState.accentColor
    val profileState by profileViewModel.state.collectAsStateWithLifecycle()
    var showThemeDialog by remember { mutableStateOf(false) }

    if (showThemeDialog) ThemeSelectionDialog(currentAccent, { themeViewModel.setAccentColor(it) }) { showThemeDialog = false }

    Scaffold(containerColor = MaterialTheme.colorScheme.background, contentWindowInsets = WindowInsets(0, 0, 0, 0)) { padding ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding)
            .padding(horizontal = 18.dp).padding(top = 4.dp, bottom = 16.dp)) {
            PetuTopBar(title = "Settings", onNavigateBack = onNavigateBack)
            Spacer(Modifier.height(12.dp))
            PetuOutlineCard(
                modifier = Modifier.fillMaxWidth().clickable(onClick = onNavigateToProfile),
                contentPadding = PaddingValues(16.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PetuAvatar(profileState.profile.name, profileState.profile.photoBase64, size = 52.dp)
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(profileState.profile.name, style = MaterialTheme.typography.titleMedium)
                        Text("Your profile", style = MaterialTheme.typography.bodySmall, color = PetuInkMuted)
                    }
                    RowChevron()
                }
            }
            Spacer(Modifier.height(18.dp))
            SectionLabel(text = "General settings", modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp))
            PetuOutlineCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            ) {
                PetuListRow(title = "Theme", subtitle = "Accent colour: ${currentAccent.label}", onClick = { showThemeDialog = true }, trailing = { RowChevron() })
                PetuListDivider()
                PetuListRow(title = "People & sharing", subtitle = "Manage people and nearby sharing", onClick = onNavigateToPeople, trailing = { RowChevron() })
                PetuListDivider()
                PetuListRow(title = "AI Model Settings", subtitle = "Choose an AI provider, then a model", onClick = onNavigateToModelSelection, trailing = { RowChevron() })
                PetuListDivider()
                PetuListRow(title = "AI Provider Keys", subtitle = "Gemini, OpenAI and Anthropic keys", onClick = onNavigateToAiProviderKeys, trailing = { RowChevron() })
                PetuListDivider()
                PetuListRow(title = "AI Prompts", subtitle = "View or customize AI instructions", onClick = onNavigateToAiPrompts, trailing = { RowChevron() })
                PetuListDivider()
                PetuListRow(title = "Backup & Restore", subtitle = "Save a backup or restore from a file", onClick = onNavigateToBackupRestore, trailing = { RowChevron() })
            }

            val settingsGroupOrder = mapOf(
                "Nutrition settings" to 0,
                "Spends settings" to 1,
                "Period settings" to 2,
            )
            miniAppSettingsEntries
                .sortedBy { settingsGroupOrder[it.title] ?: 100 }
                .forEach { entry ->
                    Spacer(Modifier.height(18.dp))
                    SectionLabel(text = entry.title, modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp))
                    val content = entry.content
                    if (content != null) content(onNavigateToEntry) else PetuOutlineCard(
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                    ) {
                        PetuListRow(
                            title = "Open ${entry.title}",
                            subtitle = entry.subtitle,
                            onClick = { onNavigateToEntry(entry.route) },
                            trailing = { RowChevron() },
                        )
                    }
                }

            Spacer(Modifier.height(18.dp))
            SectionLabel(text = "About Petu", modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp))
            PetuOutlineCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                PetuListRow(title = "About Petu", subtitle = "A personal project built for privacy", onClick = onNavigateToAboutUs, trailing = { RowChevron() })
                PetuListDivider()
                PetuListRow(title = "App walkthrough", subtitle = "Privacy, local AI and mini-apps", onClick = onNavigateToWalkthrough, trailing = { RowChevron() })
                PetuListDivider()
                PetuListRow(title = "Send feedback", subtitle = "Open your email app", onClick = { sendPetuFeedback(context) }, trailing = { RowChevron() })
            }
        }
    }
}

@Composable private fun RowChevron() = Text("›", fontSize = 18.sp, color = PetuInkMuted)

@Composable
private fun ThemeSelectionDialog(currentAccent: AccentColor, onAccentSelected: (AccentColor) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose Accent Colour") },
        text = {
            Column(Modifier.fillMaxWidth()) {
                Text("Choose a colour for buttons and highlights.",
                    style = MaterialTheme.typography.bodySmall, color = PetuInkMuted, modifier = Modifier.padding(bottom = 14.dp))
                FlowRow(
                    modifier = Modifier.fillMaxWidth().selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AccentColor.entries.forEach { accent ->
                        Column(
                            modifier = Modifier.widthIn(min = 48.dp)
                                .selectable(selected = accent == currentAccent, role = Role.RadioButton) { onAccentSelected(accent) }
                                .padding(vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Box(Modifier.size(36.dp).clip(CircleShape).background(accent.primary, CircleShape)
                                .border(if (accent == currentAccent) 3.dp else 1.dp,
                                    if (accent == currentAccent) PetuInk else PetuInkMuted.copy(alpha = 0.3f), CircleShape))
                            Text(accent.label, style = MaterialTheme.typography.labelSmall, color = PetuInkMuted)
                        }
                    }
                }
            }
        },
        confirmButton = { PetuActionButton(onClick = onDismiss) { Text("Done") } },
    )
}
