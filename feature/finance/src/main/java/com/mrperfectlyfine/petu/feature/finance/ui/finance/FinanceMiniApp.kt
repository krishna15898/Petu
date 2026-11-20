package com.mrperfectlyfine.petu.feature.finance.ui.finance

import android.app.NotificationManager
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.mrperfectlyfine.petu.core.miniapp.DashboardWidgetSize
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.navDeepLink
import androidx.navigation.toRoute
import com.mrperfectlyfine.petu.core.designsystem.theme.AppTints
import com.mrperfectlyfine.petu.core.miniapp.BackupContributor
import com.mrperfectlyfine.petu.core.miniapp.ChannelSpec
import com.mrperfectlyfine.petu.core.miniapp.MiniApp
import com.mrperfectlyfine.petu.core.miniapp.MiniAppManifest
import com.mrperfectlyfine.petu.core.miniapp.ProfileRoute
import com.mrperfectlyfine.petu.core.miniapp.SettingsEntry
import com.mrperfectlyfine.petu.feature.finance.domain.async.FinanceLocalAiScheduler
import com.mrperfectlyfine.petu.feature.finance.domain.service.FinanceBackupContributor
import com.mrperfectlyfine.petu.feature.finance.ui.editor.FinanceTxnEditorScreen
import com.mrperfectlyfine.petu.feature.finance.ui.home.FinanceHomeScreen
import com.mrperfectlyfine.petu.feature.finance.ui.list.FinanceTransactionsScreen
import com.mrperfectlyfine.petu.feature.finance.ui.navigation.FinanceCategoriesRoute
import com.mrperfectlyfine.petu.feature.finance.ui.settings.FinanceCategoriesScreen
import com.mrperfectlyfine.petu.feature.finance.ui.navigation.FinanceAccountsRoute
import com.mrperfectlyfine.petu.feature.finance.ui.navigation.FinanceAnalysisRulesRoute
import com.mrperfectlyfine.petu.feature.finance.ui.rules.FinanceAnalysisRulesScreen
import com.mrperfectlyfine.petu.feature.finance.ui.navigation.FinanceTrackedAppsRoute
import com.mrperfectlyfine.petu.feature.finance.ui.navigation.FinanceAddTrackedAppsRoute
import com.mrperfectlyfine.petu.feature.finance.ui.settings.FinanceTrackedAppsScreen
import com.mrperfectlyfine.petu.feature.finance.ui.navigation.FinanceCapturedMessagesRoute
import com.mrperfectlyfine.petu.feature.finance.ui.navigation.FinanceHomeRoute
import com.mrperfectlyfine.petu.feature.finance.ui.navigation.FinancePeopleRoute
import com.mrperfectlyfine.petu.feature.finance.ui.navigation.FinanceSourcesRoute
import com.mrperfectlyfine.petu.feature.finance.ui.settlements.FinanceSettlementsScreen
import com.mrperfectlyfine.petu.feature.finance.ui.navigation.FinanceSettlementsRoute
import com.mrperfectlyfine.petu.feature.finance.ui.navigation.FinanceTransactionsRoute
import com.mrperfectlyfine.petu.feature.finance.ui.navigation.FinanceTxnEditorRoute
import com.mrperfectlyfine.petu.feature.finance.ui.settings.FinanceAccountsScreen
import com.mrperfectlyfine.petu.feature.finance.ui.settings.FinanceCapturedMessagesScreen
import com.mrperfectlyfine.petu.feature.finance.ui.settings.FinanceSourcesScreen
import com.mrperfectlyfine.petu.feature.finance.ui.settings.FinanceSettingsContent
import com.mrperfectlyfine.petu.feature.finance.ui.sharing.FinancePeopleScreen
import javax.inject.Inject
import javax.inject.Provider

class FinanceMiniApp @Inject constructor(
    private val financeBackupContributor: Provider<FinanceBackupContributor>,
) : MiniApp {
    override val manifest = MiniAppManifest(
        id = "finance",
        displayName = "Spends",
        icon = Icons.Filled.AccountBalanceWallet,
        accentColor = AppTints.Finance.accent,
        entryRoute = FinanceHomeRoute,
        order = 4,
        defaultWidgetSize = DashboardWidgetSize.WIDE,
    )

    override val dashboardCard: @Composable (DashboardWidgetSize, Modifier) -> Unit = { size, modifier ->
        FinanceDashboardCard(size, modifier)
    }

    override val settingsEntries = listOf(
        SettingsEntry(
            "Spends settings",
            "Accounts, capture and sharing",
            Icons.Filled.AccountBalanceWallet,
            FinanceSourcesRoute,
            content = { navigate ->
                FinanceSettingsContent(
                    onViewCapturedNotifications = { navigate(FinanceCapturedMessagesRoute) },
                    onViewTrackedApps = { navigate(FinanceTrackedAppsRoute) },
                    onViewCategories = { navigate(FinanceCategoriesRoute) },
                    onViewAccounts = { navigate(FinanceAccountsRoute) },
                    onViewAnalysisRules = { navigate(FinanceAnalysisRulesRoute()) },
                    showPeopleShortcut = false,
                )
            },
        ),
    )

    override val backupContributor: BackupContributor
        get() = financeBackupContributor.get()

    override val notificationChannels = listOf(
        ChannelSpec(
            FinanceLocalAiScheduler.CHANNEL_ID,
            FinanceLocalAiScheduler.CHANNEL_NAME,
            NotificationManager.IMPORTANCE_DEFAULT,
            "Completion and failure notifications for local transaction analysis",
        ),
    )

    override val workers = listOf(
        com.mrperfectlyfine.petu.core.miniapp.WorkerRegistration("finance.notification-retention", {
            androidx.work.PeriodicWorkRequestBuilder<com.mrperfectlyfine.petu.feature.finance.domain.ingestion.NotificationRetentionWorker>(
                1, java.util.concurrent.TimeUnit.DAYS,
            ).build()
        }),
    )

    override fun NavGraphBuilder.registerNavGraph(navController: NavHostController) {
        composable<FinanceHomeRoute> {
            FinanceHomeScreen(
                onNavigateBack = { navController.popBackStack() },
                onNavigateToTransactions = { category, month ->
                    navController.navigate(FinanceTransactionsRoute(category, month.toString()))
                },
                onNavigateToEditor = { navController.navigate(FinanceTxnEditorRoute()) },
                onNavigateToEditTxn = { navController.navigate(FinanceTxnEditorRoute(it)) },
                onNavigateToSources = { navController.navigate(FinanceSourcesRoute) },
                onNavigateToSettlements = { navController.navigate(FinanceSettlementsRoute) },
            )
        }
        composable<FinanceSettlementsRoute> {
            FinanceSettlementsScreen(
                onBack = { navController.popBackStack() },
                onOpenTransaction = { navController.navigate(FinanceTxnEditorRoute(it)) },
            )
        }
        composable<FinanceTransactionsRoute> {
            FinanceTransactionsScreen(
                onNavigateBack = { navController.popBackStack() },
                onNavigateToEditor = { navController.navigate(FinanceTxnEditorRoute(it)) },
            )
        }
        composable<FinanceTxnEditorRoute>(
            deepLinks = listOf(navDeepLink<FinanceTxnEditorRoute>(basePath = "petu://finance/transaction")),
        ) { entry ->
            val route = entry.toRoute<FinanceTxnEditorRoute>()
            FinanceTxnEditorScreen(
                route.txnId,
                { navController.popBackStack() },
                { navController.navigate(FinancePeopleRoute) },
                onNavigateToAnalysisRule = { navController.navigate(FinanceAnalysisRulesRoute(ruleId = it, appliedTxnId = route.txnId)) },
            )
        }
        composable<FinanceSourcesRoute> {
            FinanceSourcesScreen(
                onNavigateBack = { navController.popBackStack() },
                onViewCapturedNotifications = { navController.navigate(FinanceCapturedMessagesRoute) },
                onViewTrackedApps = { navController.navigate(FinanceTrackedAppsRoute) },
                onViewCategories = { navController.navigate(FinanceCategoriesRoute) },
                onViewAccounts = { navController.navigate(FinanceAccountsRoute) },
                onManagePeople = { navController.navigate(FinancePeopleRoute) },
                onViewAnalysisRules = { navController.navigate(FinanceAnalysisRulesRoute()) },
            )
        }
        composable<FinanceCategoriesRoute> {
            FinanceCategoriesScreen(onNavigateBack = { navController.popBackStack() })
        }
        composable<FinanceAccountsRoute> {
            FinanceAccountsScreen(onNavigateBack = { navController.popBackStack() })
        }
        composable<FinanceAnalysisRulesRoute>(
            deepLinks = listOf(navDeepLink<FinanceAnalysisRulesRoute>(basePath = "petu://finance/analysis-rules")),
        ) { entry ->
            val route = entry.toRoute<FinanceAnalysisRulesRoute>()
            FinanceAnalysisRulesScreen(
                onNavigateBack = { navController.popBackStack() },
                initialRuleId = route.ruleId,
                previewId = route.previewId,
                appliedTxnId = route.appliedTxnId,
            )
        }
        composable<FinanceTrackedAppsRoute> {
            FinanceTrackedAppsScreen(onNavigateBack = { navController.popBackStack() },
                onAddApp = { navController.navigate(FinanceAddTrackedAppsRoute) })
        }
        composable<FinanceAddTrackedAppsRoute> {
            FinanceTrackedAppsScreen(onNavigateBack = { navController.popBackStack() }, onAddApp = {}, picker = true)
        }
        composable<FinanceCapturedMessagesRoute> {
            FinanceCapturedMessagesScreen(
                onNavigateBack = { navController.popBackStack() },
                onOpenTransaction = { navController.navigate(FinanceTxnEditorRoute(it)) },
            )
        }
        composable<FinancePeopleRoute>(
            deepLinks = listOf(navDeepLink<FinancePeopleRoute>(basePath = "petu://finance/people")),
        ) {
            FinancePeopleScreen(
                onNavigateBack = { navController.popBackStack() },
                onEditProfile = { navController.navigate(ProfileRoute) },
            )
        }
    }
}
