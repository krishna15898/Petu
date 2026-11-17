package com.mrperfectlyfine.petu.core.miniapp

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController

/** A feature registered with the shell through a Hilt multibinding. */
interface MiniApp {
    val manifest: MiniAppManifest
    fun NavGraphBuilder.registerNavGraph(navController: NavHostController)

    val dashboardCard: (@Composable (size: DashboardWidgetSize, modifier: Modifier) -> Unit)?
        get() = null
    val appPrompt: MiniAppPrompt?
        get() = null
    val settingsEntries: List<SettingsEntry>
        get() = emptyList()
    val backupContributor: BackupContributor?
        get() = null
    val workers: List<WorkerRegistration>
        get() = emptyList()
    val notificationChannels: List<ChannelSpec>
        get() = emptyList()

    /** Feature-owned process work that follows the Activity foreground generically. */
    fun onAppForegroundChanged(isForeground: Boolean) = Unit
}

/** A feature-owned prompt that can appear over any shell destination. */
data class MiniAppPrompt(
    val notificationPath: String,
    val content: @Composable (openFromNotification: Boolean) -> Unit,
)
