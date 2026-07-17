package com.example.petu.ui.navigation

import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import com.example.petu.ui.settings.ModelSelectionScreen
import com.example.petu.ui.settings.SettingsScreen
import com.example.petu.ui.settings.BackupRestoreScreen
import com.example.petu.feature.nutrition.ui.navigation.CaptureRoute

@Composable
fun AppNavHost() {
    val navController = rememberNavController()
    val registry = hiltViewModel<MiniAppRegistryHolder>().registry
    val nutritionApp = registry.byId("nutrition")
    val todoApp = registry.byId("todo")
    val notesApp = registry.byId("notes")
    val periodApp = registry.byId("period")
    val financeApp = registry.byId("finance")

    val currentRoute = navController.currentBackStackEntryAsState().value?.destination?.route
    val selectedTab = when (currentRoute) {
        HomeRoute::class.qualifiedName -> PetuNavTab.Home
        AppsRoute::class.qualifiedName -> PetuNavTab.Apps
        SettingsRoute::class.qualifiedName -> PetuNavTab.Settings
        else -> null
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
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
                // navigationBarsPadding() first so the pill clears the phone's system
                // nav bar (gesture strip or back/home/apps buttons) on every device,
                // then its own visual margin inside that already-safe area.
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 8.dp),
            )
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

            composable<SettingsRoute> {
                SettingsScreen(
                    onNavigateBack = {
                        navController.popBackStack()
                    },
                    onNavigateToModelSelection = {
                        navController.navigate(ModelSelectionRoute)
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
