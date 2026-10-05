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
import com.example.petu.core.common.NotificationNavigationContract
import com.example.petu.core.miniapp.MiniApp
import com.example.petu.core.miniapp.ProfileRoute
import com.example.petu.feature.finance.ui.navigation.FinanceTxnEditorRoute
import com.example.petu.feature.nutrition.ui.navigation.AnalysisRoute
import com.example.petu.ui.dashboard.DashboardScreen
import com.example.petu.ui.profile.ProfileScreen
import com.example.petu.ui.settings.AiProviderKeysScreen
import com.example.petu.ui.settings.BackupRestoreScreen
import com.example.petu.ui.settings.ModelSelectionScreen
import com.example.petu.ui.settings.SettingsScreen

@Composable
fun AppNavHost(
    notificationOpenRequest: NotificationOpenRequest? = null,
    onNotificationOpenRequestConsumed: () -> Unit = {},
) {
    val navController = rememberNavController()
    val registry = hiltViewModel<MiniAppRegistryHolder>().registry
    val visibleApps = registry.apps.filter { it.manifest.visibleInShell }

    var activeMiniAppId by rememberSaveable { mutableStateOf<String?>(null) }
    val activeMiniApp = activeMiniAppId?.let(registry::byId)?.takeIf { it.manifest.visibleInShell }
    var activeTab by rememberSaveable { mutableStateOf(PetuNavTab.Home) }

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
        if (currentRoute == HomeRoute::class.qualifiedName) {
            activeTab = PetuNavTab.Home
            activeMiniAppId = null
        }
    }

    LaunchedEffect(notificationOpenRequest) {
        val request = notificationOpenRequest ?: return@LaunchedEffect
        when (request.target) {
            NotificationNavigationContract.TARGET_FINANCE_TRANSACTION -> {
                activeMiniAppId = "finance"
                activeTab = PetuNavTab.Apps
                navController.navigate(FinanceTxnEditorRoute(request.entityId)) {
                    launchSingleTop = true
                }
            }
            NotificationNavigationContract.TARGET_NUTRITION_MEAL -> {
                activeMiniAppId = "nutrition"
                activeTab = PetuNavTab.Apps
                navController.navigate(AnalysisRoute(mealId = request.entityId)) {
                    launchSingleTop = true
                }
            }
        }
        onNotificationOpenRequestConsumed()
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
                    miniAppSettingsEntries = visibleApps.flatMap { it.settingsEntries },
                    onNavigateToEntry = { route -> navController.navigate(route) },
                    onNavigateToProfile = { navController.navigate(ProfileRoute) },
                )
            }
        }
    }
}
