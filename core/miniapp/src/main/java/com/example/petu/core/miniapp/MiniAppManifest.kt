package com.example.petu.core.miniapp

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector

data class MiniAppManifest(
    val id: String,                 // "nutrition", "finance", "todo", "notes"
    val displayName: String,
    val icon: ImageVector,
    val accentColor: Color? = null, // optional per-app tint inside the global theme
    val entryRoute: Any,            // type-safe @Serializable route object
    val order: Int,                 // grid/dashboard ordering
)

data class SettingsEntry(
    val title: String,
    val subtitle: String?,
    val icon: ImageVector,
    val route: Any,                 // handled inside the feature's own nav graph
)
