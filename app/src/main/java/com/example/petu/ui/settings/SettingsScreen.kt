package com.example.petu.ui.settings

import android.content.Context
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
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
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.petu.BuildConfig
import androidx.core.net.toUri
import com.example.petu.data.preferences.Theme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onNavigateBack: () -> Unit,
    onNavigateToModelSelection: () -> Unit,
    onNavigateToAiProviderKeys: () -> Unit,
    onNavigateToNutritionTargets: () -> Unit,
    onNavigateToExportImport: () -> Unit,
    onNavigateToSavedMeals: () -> Unit,
    themeViewModel: ThemeViewModel = hiltViewModel()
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

    Scaffold(
        topBar = { TopAppBar(title = { Text("Settings") }, navigationIcon = { IconButton(onClick = onNavigateBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Go back") } }) }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding)
        ) {
            item {
                SettingsItem(
                    title = "Theme",
                    subtitle = "Current: ${currentTheme.name.lowercase().replaceFirstChar { it.uppercase() }}",
                    onClick = { showThemeDialog = true }
                )
                HorizontalDivider()
            }
            item {
                SettingsItem(
                    title = "AI Model Settings",
                    subtitle = "Choose between online and local models",
                    onClick = onNavigateToModelSelection
                )
                HorizontalDivider()
            }
            item {
                SettingsItem(
                    title = "AI Provider Keys",
                    subtitle = "Add your Gemini, OpenAI, Anthropic, or other API keys",
                    onClick = onNavigateToAiProviderKeys
                )
                HorizontalDivider()
            }
            item {
                SettingsItem(
                    title = "Daily Nutrition Targets",
                    subtitle = "Set your daily goals for all nutrients",
                    onClick = onNavigateToNutritionTargets
                )
                HorizontalDivider()
            }
            item {
                SettingsItem(
                    title = "Saved Meals",
                    subtitle = "Manage your saved meal presets",
                    onClick = onNavigateToSavedMeals
                )
                HorizontalDivider()
            }
            item {
                SettingsItem(
                    title = "Connect to Fitbit",
                    subtitle = "Automatically log your meals to your Fitbit account",
                    onClick = { launchFitbitAuth(context) }
                )
                HorizontalDivider()
            }
//            item originally added to test fitbit access token invalidation
//            item {
//                SettingsItem(
//                    title = "Invalidate Fitbit Token",
//                    subtitle = "Invalidate fitbit token (for testing)",
//                    onClick = onInvalidateFitbitToken // Updated onClick
//                )
//                HorizontalDivider()
//            }
            item {
                SettingsItem(
                    title = "Backup & Restore",
                    subtitle = "Save a backup or restore from a file",
                    onClick = onNavigateToExportImport
                )
                HorizontalDivider()
            }
        }
    }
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

private fun launchFitbitAuth(context: Context) {
    val clientId = BuildConfig.FITBIT_CLIENT_ID
    // The redirect URI must match exactly what you entered in the Fitbit app settings
    val redirectUri = "petuapp://logincallback"
    val scope = "nutrition profile" // Request permissions to log food and see profile

    // Construct the full authorization URL
    val authUrl = BuildConfig.FITBIT_OAUTH_2_0_AUTH_URI +
            "?response_type=code" +
            "&client_id=$clientId" +
            "&scope=${scope.replace(" ", "%20")}" +
            "&redirect_uri=$redirectUri" +
            "&expires_in=604800"

    // Use a Custom Tab to open the URL in a secure, in-app browser
    val builder = CustomTabsIntent.Builder()
    val customTabsIntent = builder.build()
    customTabsIntent.launchUrl(context, authUrl.toUri())
}

@Composable
private fun SettingsItem(
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            Text(text = subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(imageVector = Icons.Default.Settings, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
