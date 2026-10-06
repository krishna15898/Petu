package com.example.petu.core.miniapp

import androidx.compose.runtime.Composable
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController

/** A feature registered with the shell through a Hilt multibinding. */
interface MiniApp {
    val manifest: MiniAppManifest
    fun NavGraphBuilder.registerNavGraph(navController: NavHostController)

    val dashboardCard: (@Composable (onOpenApp: () -> Unit) -> Unit)?
        get() = null
    val settingsEntries: List<SettingsEntry>
        get() = emptyList()
    /** Inline feature settings hosted by the shell's single scrolling settings page. */
    @Composable
    fun SettingsContent(onNavigateToEntry: (Any) -> Unit) = Unit
    val backupContributor: BackupContributor?
        get() = null
    val workers: List<WorkerRegistration>
        get() = emptyList()
    val notificationChannels: List<ChannelSpec>
        get() = emptyList()

    /** Feature-owned process work that follows the Activity foreground generically. */
    fun onAppForegroundChanged(isForeground: Boolean) = Unit
}
