package com.mrperfectlyfine.petu.ui.navigation


import android.content.Intent

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.toRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navDeepLink
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.rememberNavController
import androidx.hilt.navigation.compose.hiltViewModel
import com.mrperfectlyfine.petu.core.designsystem.components.PetuBottomNavBar
import com.mrperfectlyfine.petu.core.designsystem.components.PetuNavTab
import com.mrperfectlyfine.petu.core.miniapp.MiniApp
import com.mrperfectlyfine.petu.core.miniapp.ProfileRoute
import com.mrperfectlyfine.petu.core.sharing.ui.PeopleRoute
import com.mrperfectlyfine.petu.core.sharing.ui.PeopleScreen
import com.mrperfectlyfine.petu.feature.finance.ui.navigation.FinanceSourcesRoute
import com.mrperfectlyfine.petu.feature.nutrition.ui.capture.TextInputViewModel
import com.mrperfectlyfine.petu.feature.nutrition.ui.navigation.CaptureRoute
import com.mrperfectlyfine.petu.ui.dashboard.DashboardScreen
import com.mrperfectlyfine.petu.ui.profile.ProfileScreen
import com.mrperfectlyfine.petu.ui.settings.AiProviderKeysScreen
import com.mrperfectlyfine.petu.ui.settings.AiPromptsScreen
import com.mrperfectlyfine.petu.ui.settings.BackupRestoreScreen
import com.mrperfectlyfine.petu.ui.settings.ModelSelectionScreen
import com.mrperfectlyfine.petu.ui.settings.AboutUsScreen
import com.mrperfectlyfine.petu.ui.settings.SettingsScreen
import com.mrperfectlyfine.petu.ui.settings.RestoreViewModel
import com.mrperfectlyfine.petu.ui.settings.RestoreEffect
import com.mrperfectlyfine.petu.ui.settings.RestoreStateDialog
import com.mrperfectlyfine.petu.ui.walkthrough.WalkthroughOverlay
import com.mrperfectlyfine.petu.ui.walkthrough.WalkthroughViewModel

@Composable
fun AppNavHost(
    walkthroughViewModel: WalkthroughViewModel,
    deepLinkIntent: Intent? = null,
    onDeepLinkHandled: () -> Unit = {},
) {
    val navController = rememberNavController()
    val registryHolder = hiltViewModel<MiniAppRegistryHolder>()
    val registry = registryHolder.registry
    val recentMiniAppId by registryHolder.recentMiniAppId.collectAsStateWithLifecycle()
    val restoreViewModel = hiltViewModel<RestoreViewModel>()
    val restoreUiState by restoreViewModel.state.collectAsStateWithLifecycle()
    val visibleApps = registry.apps.filter { it.manifest.visibleInShell }

    var activeMiniAppId by rememberSaveable { mutableStateOf<String?>(null) }
    val activeMiniApp = activeMiniAppId?.let(registry::byId)?.takeIf { it.manifest.visibleInShell }
    val dockMiniApp = activeMiniApp ?: recentMiniAppId?.let(registry::byId)?.takeIf { it.manifest.visibleInShell }
    var activeTab by rememberSaveable { mutableStateOf(PetuNavTab.Home) }

    fun openMiniApp(app: MiniApp) {
        if (!app.manifest.visibleInShell) return
        activeMiniAppId = app.manifest.id
        registryHolder.rememberMiniApp(app.manifest.id)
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

    LaunchedEffect(restoreViewModel) {
        restoreViewModel.effects.collect { effect ->
            when (effect) {
                RestoreEffect.DataReplaced -> {
                    activeMiniAppId = null
                    activeTab = PetuNavTab.Home
                    navController.navigate(HomeRoute) {
                        // Old editors must not retain snapshots of replaced rows.
                        popUpTo(navController.graph.id) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            }
        }
    }

    val currentEntry by navController.currentBackStackEntryFlow
        .collectAsStateWithLifecycle(initialValue = navController.currentBackStackEntry)
    val captureEntry = currentEntry?.takeIf { it.destination.hasRoute<CaptureRoute>() }
    val cameraVisible = if (captureEntry != null) {
        val captureViewModel = hiltViewModel<TextInputViewModel>(captureEntry)
        val photoSupported by captureViewModel.photoAnalysisSupported.collectAsStateWithLifecycle(initialValue = false)
        photoSupported
    } else {
        false
    }
    LaunchedEffect(currentEntry?.destination?.route) {
        if (navController.currentBackStackEntry?.destination?.hasRoute<HomeRoute>() == true) {
            activeTab = PetuNavTab.Home
            activeMiniAppId = null
        }
    }

    val promptApp = deepLinkIntent?.data?.takeIf { it.scheme == "petu" }?.let { uri ->
        visibleApps.firstOrNull { app ->
            app.manifest.id == uri.host && app.appPrompt?.notificationPath == uri.path
        }
    }
    visibleApps.forEach { app ->
        key(app.manifest.id) { app.appPrompt?.content?.invoke(promptApp == app) }
    }

    LaunchedEffect(deepLinkIntent) {
        val incoming = deepLinkIntent ?: return@LaunchedEffect
        if (promptApp != null) {
            onDeepLinkHandled()
            return@LaunchedEffect
        }
        when (incoming.data?.host) {
            "settings" -> {
                activeMiniAppId = null
                activeTab = PetuNavTab.Settings
            }
            else -> incoming.data?.host
                ?.let(registry::byId)
                ?.takeIf { it.manifest.visibleInShell }
                ?.let { app ->
                    activeMiniAppId = app.manifest.id
                    registryHolder.rememberMiniApp(app.manifest.id)
                    activeTab = PetuNavTab.Apps
                }
        }
        // Returning from the ChatGPT browser callback must retain the running
        // model-settings ViewModel rather than cancel its OAuth verification.
        val returnsToOpenAiSettings = incoming.data?.host == "settings" &&
            incoming.data?.path == "/ai-models" &&
            navController.currentBackStackEntry?.destination?.hasRoute<ModelSelectionRoute>() == true
        if (!returnsToOpenAiSettings) navController.handleDeepLink(incoming)
        onDeepLinkHandled()
    }


    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (!cameraVisible) PetuBottomNavBar(
                selected = activeTab,
                appsLabel = dockMiniApp?.manifest?.displayName ?: "App",
                appsIcon = dockMiniApp?.manifest?.icon,
                showAppsTab = dockMiniApp != null,
                onSelect = { tab ->
                    when (tab) {
                        PetuNavTab.Home -> goHome()
                        PetuNavTab.Apps -> {
                            val app = dockMiniApp
                            if (app == null) goHome() else {
                                activeMiniAppId = app.manifest.id
                                registryHolder.rememberMiniApp(app.manifest.id)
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
        NavHost(
            navController = navController,
            startDestination = HomeRoute,
            modifier = Modifier.padding(shellPadding).consumeWindowInsets(shellPadding)
                .then(if (cameraVisible) Modifier.navigationBarsPadding() else Modifier),
            popEnterTransition = { EnterTransition.None },
            popExitTransition = { ExitTransition.None },
            predictivePopEnterTransition = { EnterTransition.None },
            predictivePopExitTransition = { ExitTransition.None },
        ) {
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
            composable<PeopleRoute>(
                deepLinks = listOf(navDeepLink<PeopleRoute>(basePath = "petu://settings/people")),
            ) {
                PeopleScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onEditProfile = { navController.navigate(ProfileRoute) },
                )
            }
            composable<BackupRestoreRoute> {
                BackupRestoreScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onDataReplaced = restoreViewModel::onDataReplaced,
                )
            }
            composable<ModelSelectionRoute>(
                deepLinks = listOf(navDeepLink<ModelSelectionRoute>(basePath = "petu://settings/ai-models")),
            ) { ModelSelectionScreen(onNavigateBack = { navController.popBackStack() }) }
            composable<AiProviderKeysRoute> { AiProviderKeysScreen(onNavigateBack = { navController.popBackStack() }) }
            composable<AiPromptsRoute> { AiPromptsScreen(onNavigateBack = { navController.popBackStack() }) }
            composable<WalkthroughRoute> {
                com.mrperfectlyfine.petu.ui.walkthrough.WalkthroughScreen(
                    onFinish = { navController.popBackStack() }, onClose = { navController.popBackStack() },
                )
            }
            composable<AboutUsRoute> {
                AboutUsScreen(onNavigateBack = { navController.popBackStack() },
                    onOpenLegalInfo = { navController.navigate(LegalInfoRoute(it)) })
            }
            composable<LegalInfoRoute> { entry ->
                com.mrperfectlyfine.petu.ui.settings.LegalInfoScreen(entry.toRoute<LegalInfoRoute>().document,
                    onNavigateBack = { navController.popBackStack() })
            }
            composable<SettingsRoute> {
                SettingsScreen(
                    onNavigateBack = { navController.popBackStack() },
                    onNavigateToModelSelection = { navController.navigate(ModelSelectionRoute) },
                    onNavigateToAiProviderKeys = { navController.navigate(AiProviderKeysRoute) },
                    onNavigateToAiPrompts = { navController.navigate(AiPromptsRoute) },
                    onNavigateToBackupRestore = { navController.navigate(BackupRestoreRoute) },
                    onNavigateToPeople = { navController.navigate(PeopleRoute) },
                    miniAppSettingsEntries = visibleApps.flatMap { it.settingsEntries },
                    onNavigateToEntry = { route -> navController.navigate(route) },
                    onNavigateToProfile = { navController.navigate(ProfileRoute) },
                    onNavigateToWalkthrough = { navController.navigate(WalkthroughRoute) },
                    onNavigateToAboutUs = { navController.navigate(AboutUsRoute) },
                )
            }
        }
    }
    RestoreStateDialog(restoreUiState, onRecover = restoreViewModel::recoverPreviousData)
    val walkthrough by walkthroughViewModel.state.collectAsStateWithLifecycle()
    WalkthroughOverlay(walkthrough, walkthroughViewModel, onOpenSpendsSettings = {
        activeTab = PetuNavTab.Settings
        navController.navigate(FinanceSourcesRoute) { launchSingleTop = true }
    })
}
