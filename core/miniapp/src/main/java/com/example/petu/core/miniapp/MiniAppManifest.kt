package com.example.petu.core.miniapp

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

data class MiniAppManifest(
    val id: String,
    val displayName: String,
    val icon: ImageVector,
    val accentColor: Color? = null,
    val entryRoute: Any,
    val order: Int,
    /** False retains data/routes/backups while hiding the app from shell surfaces. */
    val visibleInShell: Boolean = true,
)

data class SettingsEntry(
    val title: String,
    val subtitle: String?,
    val icon: ImageVector,
    val route: Any,
    /** Optional mini-app-owned settings UI rendered directly inside the shell Settings page. */
    val inlineContent: (@Composable (onNavigate: (Any) -> Unit) -> Unit)? = null,
)
