package com.example.petu.ui.navigation

import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.rememberNavController
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.petu.core.designsystem.components.PetuBottomNavBar
import com.example.petu.core.designsystem.components.PetuNavTab
import com.example.petu.core.miniapp.MiniApp
import com.example.petu.core.miniapp.ProfileRoute
import com.example.petu.ui.dashboard.DashboardScreen
import com.example.petu.ui.profile.ProfileScreen
import com.example.petu.ui.settings.AiProviderKeysScreen
import com.example.petu.ui.settings.BackupRestoreScreen
import com.example.petu.ui.settings.ModelSelectionScreen
import com.example.petu.ui.settings.SettingsScreen
import com.example.petu.core.common.notification.NotificationDestination
import com.example.petu.feature.finance.ui.navigation.FinancePeopleRoute
import com.example.petu.feature.finance.ui.navigation.FinanceTxnEditorRoute
import com.example.petu.feature.nutrition.ui.navigation.AnalysisRoute
import com.example.petu.feature.todo.ui.navigation.TodoEditorRoute
import java.util.UUID

data class NotificationRequest(
    val destination: NotificationDestination,
    val eventId: String = UUID.randomUUID().toString(),
)

@Composable
fun AppNavHost(
    notificationRequest: NotificationRequest? = null,
    onNotificationHandled: () -> Unit = {},
) {
    val navController = rememberNavController()
    val registry = hiltViewModel<MiniAppRegistryHolder>().registry
    val visibleApps = registry.apps.filter { it.manifest.visibleInShell }

    var activeMiniAppId by rememberSaveable { mutableStateOf<String?>(null) }
    val activeMiniApp = activeMiniAppId?.let(registry::byId)
    var activeTab by rememberSaveable { mutableStateOf(PetuNavTab.Home) }

    LaunchedEffect(notificationRequest?.eventId) {
        val destination = notificationRequest?.destination ?: return@LaunchedEffect
        val route: Any = when (destination) {
            is NotificationDestination.Transaction -> FinanceTxnEditorRoute(destination.id)
            is NotificationDestination.Meal -> AnalysisRoute(mealId = destination.id)
            is NotificationDestination.Task -> TodoEditorRoute(destination.id)
            NotificationDestination.ModelSettings -> ModelSelectionRoute
            NotificationDestination.NearbySharing -> FinancePeopleRoute
        }
        activeMiniAppId = when (destination) {
            is NotificationDestination.Transaction, NotificationDestination.NearbySharing -> "finance"
            is NotificationDestination.Meal -> "nutrition"
            is NotificationDestination.Task -> "todo"
            NotificationDestination.ModelSettings -> null
        }
        activeTab = if (activeMiniAppId == null) PetuNavTab.Settings else PetuNavTab.Apps
        navController.navigate(route) {
            // A different record must get fresh editor state even when the same
            // destination is already open for a previous notification.
            popUpTo(HomeRoute)
            launchSingleTop = true
        }
        onNotificationHandled()
    }

    fun openMiniApp(app: MiniApp) {
        if (!app.manifest.visibleInShell) return
        activeMiniAppId = app.manifest.id
        activeTab = PetuNavTab.Apps
        navController.navigate(app.manifest.entryRoute) { launchSingleTop = true }
    }

    fun goHome() {
        activeMiniAppId = null
        activeTab = PetuNavTab.Home
        navController.navigate(HomeRoute) {
            popUpTo(HomeRoute) { inclusive = true }
            launchSingleTop = true
        }
    }

    val currentRoute = navController.currentBackStackEntryFlow
        .collectAsStateWithLifecycle(initialValue = navController.currentBackStackEntry)
        .value?.destination?.route
    LaunchedEffect(currentRoute) {
        if (notificationRequest == null && currentRoute == HomeRoute::class.qualifiedName) {
            activeTab = PetuNavTab.Home
            activeMiniAppId = null
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            PetuBottomNavBar(
                selected = activeTab,
                appsLabel = activeMiniApp?.manifest?.displayName ?: "App",
                appsIcon = activeMiniApp?.manifest?.icon,
                showAppsTab = activeMiniApp != null && activeTab != PetuNavTab.Home,
                onSelect = { tab ->
                    when (tab) {
                        PetuNavTab.Home -> goHome()
                        PetuNavTab.Apps -> {
                            val app = activeMiniApp
                            if (app == null) goHome() else {
                                activeTab = PetuNavTab.Apps
                                navController.navigate(app.manifest.entryRoute) {
                                    popUpTo(HomeRoute) { saveState = false }
                                    launchSingleTop = true
                                    restoreState = false
                                }
                            }
                        }
                        PetuNavTab.Settings -> {
                            activeTab = PetuNavTab.Settings
                            navController.navigate(SettingsRoute) {
                                popUpTo(HomeRoute) { saveState = false }
                                launchSingleTop = true
                            }
                        }
                    }
                },
                modifier = Modifier.navigationBarsPadding().padding(horizontal = 18.dp, vertical = 6.dp),
            )
        },
    ) { shellPadding ->
        NavHost(navController = navController, startDestination = HomeRoute, modifier = Modifier.padding(shellPadding)) {
            registry.apps.forEach { app -> with(app) { registerNavGraph(navController) } }

            composable<HomeRoute> {
                DashboardScreen(
                    apps = visibleApps,
                    onOpenApp = ::openMiniApp,
                    onEditProfile = {
                        activeTab = PetuNavTab.Settings
                        navController.navigate(ProfileRoute)
                    },
                )
            }
            composable<AppsRoute> { LaunchedEffect(Unit) { goHome() } }
            composable<ProfileRoute> { ProfileScreen(onNavigateBack = { navController.popBackStack() }) }
            composable<BackupRestoreRoute> { BackupRestoreScreen(onNavigateBack = { navController.popBackStack() }) }
            composable<ModelSelectionRoute> { ModelSelectionScreen(onNavigateBack = { navController.popBackStack() }) }
            composable<AiProviderKeysRoute> { AiProviderKeysScreen(onNavigateBack = { navController.popBackStack() }) }
            composable<SettingsRoute> {
                SettingsScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToModelSelection = { navController.navigate(ModelSelectionRoute) },
                    onNavigateToAiProviderKeys = { navController.navigate(AiProviderKeysRoute) },
                    onNavigateToBackupRestore = { navController.navigate(BackupRestoreRoute) },
                    miniApps = visibleApps,
                    onNavigateToEntry = { route -> navController.navigate(route) },
                    onNavigateToProfile = { navController.navigate(ProfileRoute) },
                )
            }
        }
    }
}
