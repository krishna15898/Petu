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
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.petu.core.designsystem.components.PetuBottomNavBar
import com.example.petu.core.designsystem.components.PetuNavTab
import com.example.petu.core.miniapp.MiniApp
import com.example.petu.feature.finance.ui.navigation.FinancePeopleRoute
import com.example.petu.feature.finance.ui.navigation.FinanceProfileRoute
import com.example.petu.ui.dashboard.DashboardScreen
import com.example.petu.ui.settings.AiProviderKeysScreen
import com.example.petu.ui.settings.BackupRestoreScreen
import com.example.petu.ui.settings.ModelSelectionScreen
import com.example.petu.ui.settings.SettingsScreen

private val visibleMiniAppIds = setOf("nutrition", "finance", "period")

@Composable
fun AppNavHost() {
    val navController = rememberNavController()
    val registry = hiltViewModel<MiniAppRegistryHolder>().registry
    val nutritionApp = registry.byId("nutrition")
    val periodApp = registry.byId("period")
    val financeApp = registry.byId("finance")

    var activeMiniAppId by rememberSaveable { mutableStateOf<String?>(null) }
    val activeMiniApp = activeMiniAppId?.takeIf { it in visibleMiniAppIds }?.let(registry::byId)
    var activeTab by rememberSaveable { mutableStateOf(PetuNavTab.Home) }

    fun openMiniApp(app: MiniApp?) {
        app ?: return
        if (app.manifest.id !in visibleMiniAppIds) return
        activeMiniAppId = app.manifest.id
        activeTab = PetuNavTab.Apps
        navController.navigate(app.manifest.entryRoute) {
            launchSingleTop = true
        }
    }

    fun goHome() {
        activeMiniAppId = null
        activeTab = PetuNavTab.Home
        navController.navigate(HomeRoute) {
            popUpTo(HomeRoute) { inclusive = true }
            launchSingleTop = true
        }
    }

    val currentRoute = navController.currentBackStackEntryAsState().value?.destination?.route
    LaunchedEffect(currentRoute) {
        if (currentRoute == HomeRoute::class.qualifiedName) {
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
                showAppsTab = activeMiniApp != null && activeTab != PetuNavTab.Home,
                onSelect = { tab ->
                    when (tab) {
                        PetuNavTab.Home -> goHome()
                        PetuNavTab.Apps -> {
                            val app = activeMiniApp
                            if (app == null) {
                                goHome()
                            } else {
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
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 6.dp),
            )
        },
    ) { shellPadding ->
        NavHost(
            navController = navController,
            startDestination = HomeRoute,
            modifier = Modifier.padding(shellPadding),
        ) {
            // Hidden mini-apps remain registered so old deep links/backups don't lose data,
            // but Home/Settings expose only Nutrition, Spends and Period.
            registry.apps.forEach { app ->
                with(app) { registerNavGraph(navController) }
            }

            composable<HomeRoute> {
                DashboardScreen(
                    onNavigateToNutrition = { openMiniApp(nutritionApp) },
                    onNavigateToPeriod = { openMiniApp(periodApp) },
                    onNavigateToFinance = { openMiniApp(financeApp) },
                    onEditProfile = {
                        activeTab = PetuNavTab.Settings
                        navController.navigate(FinanceProfileRoute)
                    },
                    onManagePeople = {
                        activeTab = PetuNavTab.Settings
                        navController.navigate(FinancePeopleRoute)
                    },
                    nutritionDashboardCard = nutritionApp?.dashboardCard ?: {},
                    periodDashboardCard = periodApp?.dashboardCard ?: {},
                    financeDashboardCard = financeApp?.dashboardCard ?: {},
                )
            }

            // Compatibility only: the separate Apps page no longer exists.
            composable<AppsRoute> {
                LaunchedEffect(Unit) { goHome() }
            }

            composable<BackupRestoreRoute> {
                BackupRestoreScreen(onNavigateBack = { navController.popBackStack() })
            }

            composable<ModelSelectionRoute> {
                ModelSelectionScreen(onNavigateBack = { navController.popBackStack() })
            }

            composable<AiProviderKeysRoute> {
                AiProviderKeysScreen(onNavigateBack = { navController.popBackStack() })
            }

            composable<SettingsRoute> {
                SettingsScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToModelSelection = { navController.navigate(ModelSelectionRoute) },
                    onNavigateToAiProviderKeys = { navController.navigate(AiProviderKeysRoute) },
                    onNavigateToBackupRestore = { navController.navigate(BackupRestoreRoute) },
                    miniAppSettingsEntries = registry.apps
                        .filter { it.manifest.id in visibleMiniAppIds }
                        .flatMap { it.settingsEntries },
                    onNavigateToEntry = { route -> navController.navigate(route) },
                    onNavigateToProfile = { navController.navigate(FinanceProfileRoute) },
                    onNavigateToPeople = { navController.navigate(FinancePeopleRoute) },
                )
            }
        }
    }
}
