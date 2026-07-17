package com.example.petu.ui.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.petu.core.designsystem.components.PetuBottomNavBar
import com.example.petu.core.designsystem.components.PetuNavTab
import com.example.petu.ui.apps.AppsScreen
import com.example.petu.ui.dashboard.DashboardScreen
import com.example.petu.ui.settings.AiProviderKeysScreen
import com.example.petu.ui.settings.ModelSelectionScreen
import com.example.petu.ui.settings.SettingsScreen
import com.example.petu.ui.settings.BackupRestoreScreen
import com.example.petu.feature.nutrition.ui.navigation.CaptureRoute

/** Routes that keep the Home/Apps/Settings tab strip visible: the three shell screens plus
 * every mini-app's own entry/home screen. Deeper screens (editors, forms, capture flows) hide
 * it so they get full-screen focus with just their own back chevron. */
private fun topLevelRouteNames(registry: com.example.petu.core.miniapp.MiniAppRegistry): Set<String> =
    buildSet {
        add(requireNotNull(HomeRoute::class.qualifiedName))
        add(requireNotNull(AppsRoute::class.qualifiedName))
        add(requireNotNull(SettingsRoute::class.qualifiedName))
        registry.apps.forEach { app ->
            app.manifest.entryRoute::class.qualifiedName?.let(::add)
        }
    }

@Composable
fun AppNavHost() {
    val navController = rememberNavController()
    val registry = hiltViewModel<MiniAppRegistryHolder>().registry
    val nutritionApp = registry.byId("nutrition")
    val todoApp = registry.byId("todo")
    val notesApp = registry.byId("notes")
    val periodApp = registry.byId("period")
    val financeApp = registry.byId("finance")

    val topLevelRoutes = remember(registry) { topLevelRouteNames(registry) }
    val currentRoute = navController.currentBackStackEntryAsState().value?.destination?.route
    val showBottomNav = currentRoute in topLevelRoutes
    val selectedTab = when (currentRoute) {
        HomeRoute::class.qualifiedName -> PetuNavTab.Home
        AppsRoute::class.qualifiedName -> PetuNavTab.Apps
        SettingsRoute::class.qualifiedName -> PetuNavTab.Settings
        else -> null
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (showBottomNav) {
                PetuBottomNavBar(
                    selected = selectedTab ?: PetuNavTab.Apps,
                    onSelect = { tab ->
                        val target = when (tab) {
                            PetuNavTab.Home -> HomeRoute
                            PetuNavTab.Apps -> AppsRoute
                            PetuNavTab.Settings -> SettingsRoute
                        }
                        navController.navigate(target) {
                            popUpTo(HomeRoute) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    modifier = Modifier
                        .padding(horizontal = 18.dp)
                        .padding(bottom = 16.dp),
                )
            }
        },
    ) { shellPadding ->
        NavHost(
            navController = navController,
            startDestination = HomeRoute,
            modifier = Modifier.padding(shellPadding),
        ) {
            // Each mini-app owns and registers its own nested nav graph; the shell only
            // knows manifest.entryRoute (see :core:miniapp's MiniApp contract).
            registry.apps.forEach { app ->
                with(app) { registerNavGraph(navController) }
            }

            composable<BackupRestoreRoute> {
                BackupRestoreScreen(
                    onNavigateBack = {
                        navController.popBackStack()
                    }
                )
            }

            composable<HomeRoute> {
                DashboardScreen(
                    onNavigateToCapture = { navController.navigate(CaptureRoute) },
                    onNavigateToNutrition = { navController.navigate(requireNotNull(nutritionApp).manifest.entryRoute) },
                    onNavigateToTodo = { navController.navigate(requireNotNull(todoApp).manifest.entryRoute) },
                    onNavigateToNotes = { navController.navigate(requireNotNull(notesApp).manifest.entryRoute) },
                    onNavigateToPeriod = { navController.navigate(requireNotNull(periodApp).manifest.entryRoute) },
                    onNavigateToFinance = { navController.navigate(requireNotNull(financeApp).manifest.entryRoute) },
                    nutritionDashboardCard = nutritionApp?.dashboardCard ?: {},
                    todoDashboardCard = todoApp?.dashboardCard ?: {},
                    notesDashboardCard = notesApp?.dashboardCard ?: {},
                    periodDashboardCard = periodApp?.dashboardCard ?: {},
                    financeDashboardCard = financeApp?.dashboardCard ?: {},
                )
            }

            composable<AppsRoute> {
                AppsScreen(
                    onNavigateToNutrition = { navController.navigate(requireNotNull(nutritionApp).manifest.entryRoute) },
                    onNavigateToTodo = { navController.navigate(requireNotNull(todoApp).manifest.entryRoute) },
                    onNavigateToNotes = { navController.navigate(requireNotNull(notesApp).manifest.entryRoute) },
                    onNavigateToPeriod = { navController.navigate(requireNotNull(periodApp).manifest.entryRoute) },
                    onNavigateToFinance = { navController.navigate(requireNotNull(financeApp).manifest.entryRoute) },
                )
            }

            composable<ModelSelectionRoute> {
                ModelSelectionScreen(
                    onNavigateBack = {
                        navController.popBackStack()
                    }
                )
            }

            composable<AiProviderKeysRoute> {
                AiProviderKeysScreen(
                    onNavigateBack = {
                        navController.popBackStack()
                    }
                )
            }

            composable<SettingsRoute> {
                SettingsScreen(
                    onNavigateBack = {
                        navController.popBackStack()
                    },
                    onNavigateToModelSelection = {
                        navController.navigate(ModelSelectionRoute)
                    },
                    onNavigateToAiProviderKeys = {
                        navController.navigate(AiProviderKeysRoute)
                    },
                    onNavigateToBackupRestore = {
                        navController.navigate(BackupRestoreRoute)
                    },
                    miniAppSettingsEntries = registry.apps.flatMap { it.settingsEntries },
                    onNavigateToEntry = { route -> navController.navigate(route) },
                )
            }
        }
    }
}
