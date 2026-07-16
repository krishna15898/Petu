package com.example.petu.core.miniapp

import androidx.compose.runtime.Composable
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController

/**
 * A feature module that registers itself with the shell via a Hilt multibinding.
 * The shell discovers mini-apps at runtime from the injected set - it has no
 * compile-time knowledge of which apps exist.
 *
 * `workers`/`requiredPermissions`/`notificationChannels` are deliberately not part
 * of this contract yet - their backing systems (WorkManager registration, the
 * shared permission UI, notification-channel setup) don't exist yet either. They'll
 * be added, with defaults, once those phases land - every field here already
 * defaults so that's an additive, non-breaking change for existing MiniApp
 * implementations.
 */
interface MiniApp {

    /** Static identity + presentation metadata. */
    val manifest: MiniAppManifest

    /**
     * Contribute this app's nested navigation graph to the root NavHost.
     * The feature owns every route inside its graph; the shell only knows
     * [MiniAppManifest.entryRoute].
     */
    fun NavGraphBuilder.registerNavGraph(navController: NavHostController)

    /**
     * Optional dashboard card rendered on the shell home screen
     * (e.g. "1,430 kcal today", "₹12,400 spent this month", "3 tasks due").
     * Null = the app appears only in the grid.
     */
    val dashboardCard: (@Composable (onOpenApp: () -> Unit) -> Unit)?
        get() = null

    /** Entries appended to the shell's Settings hub, each with its own route. */
    val settingsEntries: List<SettingsEntry>
        get() = emptyList()

    /** Participation in unified backup/export/import. See 02-data-and-backup.md. */
    val backupContributor: BackupContributor?
        get() = null
}
