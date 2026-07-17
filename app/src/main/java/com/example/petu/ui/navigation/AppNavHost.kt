package com.example.petu.ui.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.petu.ui.apps.AppsScreen
import com.example.petu.ui.dashboard.DashboardScreen
import com.example.petu.ui.settings.AiProviderKeysScreen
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

    NavHost(
        navController = navController,
        startDestination = HomeRoute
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
                onNavigateToApps = { navController.navigate(AppsRoute) },
                onNavigateToSettings = { navController.navigate(SettingsRoute) },
                nutritionDashboardCard = nutritionApp?.dashboardCard ?: {},
                todoDashboardCard = todoApp?.dashboardCard ?: {},
                notesDashboardCard = notesApp?.dashboardCard ?: {},
                periodDashboardCard = periodApp?.dashboardCard ?: {},
            )
        }

        composable<AppsRoute> {
            AppsScreen(
                onNavigateToNutrition = { navController.navigate(requireNotNull(nutritionApp).manifest.entryRoute) },
                onNavigateToTodo = { navController.navigate(requireNotNull(todoApp).manifest.entryRoute) },
                onNavigateToNotes = { navController.navigate(requireNotNull(notesApp).manifest.entryRoute) },
                onNavigateToPeriod = { navController.navigate(requireNotNull(periodApp).manifest.entryRoute) },
                onNavigateToHome = {
                    navController.navigate(HomeRoute) {
                        popUpTo(HomeRoute::class) { inclusive = true }
                    }
                },
                onNavigateToSettings = { navController.navigate(SettingsRoute) }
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
