package com.mrperfectlyfine.petu.core.miniapp

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.runtime.Composable

data class MiniAppManifest(
    val id: String,
    val displayName: String,
    val icon: ImageVector,
    val accentColor: Color? = null,
    val entryRoute: Any,
    val order: Int,
    /** False retains data/routes/backups while hiding the app from shell surfaces. */
    val visibleInShell: Boolean = true,
    val defaultWidgetSize: DashboardWidgetSize = DashboardWidgetSize.COMPACT,
)

data class SettingsEntry(
    val title: String,
    val subtitle: String?,
    val icon: ImageVector,
    val route: Any,
    /** Feature-owned settings group, shared by the shell and the feature's settings page. */
    val content: (@Composable (onNavigate: (Any) -> Unit) -> Unit)? = null,
)
