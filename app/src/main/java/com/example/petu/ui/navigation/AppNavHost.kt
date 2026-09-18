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
    val financeApp = registry.byId("finance")
    val investmentsApp = registry.byId("investments")

    // The mini-app most recently opened, so the center tab can take you back to it
    // (and wherever you were inside it) instead of always showing the app picker.
    var activeMiniAppId by rememberSaveable { mutableStateOf<String?>(null) }
    val activeMiniApp = activeMiniAppId?.let(registry::byId)

    // Which bottom tab reads as selected - tracked explicitly rather than derived
    // from the current route, because a route alone can't tell "reached via
    // Settings" from "reached by opening the mini-app": a mini-app's own settings
    // screen (e.g. nutrition's Nutrition Targets, reached via Settings ->
    // onNavigateToEntry) is registered in the exact same flat NavHost as that
    // mini-app's main screens via its registerNavGraph(), so it's otherwise
    // indistinguishable from actually being inside that mini-app. Only set this at
    // explicit entry points (a tab tap, or openMiniApp) - navigating further within
    // a section (Settings -> AI Provider Keys, Settings -> Nutrition Targets) must
    // never touch it, so it stays correct for the whole excursion.
    var activeTab by rememberSaveable { mutableStateOf(PetuNavTab.Home) }

    fun openMiniApp(app: MiniApp?) {
        app ?: return
        activeMiniAppId = app.manifest.id
        activeTab = PetuNavTab.Apps
        navController.navigate(app.manifest.entryRoute)
    }

    val currentRoute = navController.currentBackStackEntryAsState().value?.destination?.route
    LaunchedEffect(currentRoute) {
        // The one route every section's back stack can bottom out at - resync here
        // regardless of which tab was previously active, so the system back button
        // returning to Home is always reflected correctly.
        if (currentRoute == HomeRoute::class.qualifiedName) {
            activeTab = PetuNavTab.Home
        }
    }
    val selectedTab = activeTab

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            PetuBottomNavBar(
                selected = selectedTab,
                appsLabel = activeMiniApp?.manifest?.displayName ?: PetuNavTab.Apps.label,
                onSelect = { tab ->
                    activeTab = tab
                    when (tab) {
                        PetuNavTab.Home -> {
                            // Deliberately no saveState/restoreState here: Home must
                            // always land on a fresh Dashboard, not a possibly-stale
                            // restored instance from a previous visit.
                            navController.navigate(HomeRoute) {
                                popUpTo(HomeRoute) { inclusive = true }
                                launchSingleTop = true
                            }
                        }
                        PetuNavTab.Apps -> {
                            val target = activeMiniApp?.manifest?.entryRoute ?: AppsRoute
                            // The center tab is a home button for the active mini-app,
                            // not a "resume wherever I was" shortcut. Drop the mini-app
                            // sub-stack so Analysis/Text Input/etc. always return to its
                            // manifest entry screen.
                            navController.navigate(target) {
                                popUpTo(HomeRoute) { saveState = false }
                                launchSingleTop = true
                                restoreState = false
                            }
                        }
                        PetuNavTab.Settings -> {
                            navController.navigate(SettingsRoute) {
                                popUpTo(HomeRoute) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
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
                    onNavigateToNutrition = { openMiniApp(nutritionApp) },
                    onNavigateToTodo = { openMiniApp(todoApp) },
                    onNavigateToNotes = { openMiniApp(notesApp) },
                    onNavigateToPeriod = { openMiniApp(periodApp) },
                    onNavigateToFinance = { openMiniApp(financeApp) },
                    onNavigateToInvestments = { openMiniApp(investmentsApp) },
                    nutritionDashboardCard = nutritionApp?.dashboardCard ?: {},
                    todoDashboardCard = todoApp?.dashboardCard ?: {},
                    notesDashboardCard = notesApp?.dashboardCard ?: {},
                    periodDashboardCard = periodApp?.dashboardCard ?: {},
                    financeDashboardCard = financeApp?.dashboardCard ?: {},
                    investmentsDashboardCard = investmentsApp?.dashboardCard ?: {},
                )
            }

            composable<AppsRoute> {
                AppsScreen(
                    onNavigateToNutrition = { openMiniApp(nutritionApp) },
                    onNavigateToTodo = { openMiniApp(todoApp) },
                    onNavigateToNotes = { openMiniApp(notesApp) },
                    onNavigateToPeriod = { openMiniApp(periodApp) },
                    onNavigateToFinance = { openMiniApp(financeApp) },
                    onNavigateToInvestments = { openMiniApp(investmentsApp) },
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
