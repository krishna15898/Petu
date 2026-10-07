package com.example.petu.feature.finance.ui.finance

import android.app.NotificationManager
import android.content.Context
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.runtime.Composable
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.navDeepLink
import androidx.navigation.toRoute
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import com.example.petu.core.datastore.profile.ProfileStore
import com.example.petu.core.designsystem.theme.AppTints
import com.example.petu.core.miniapp.BackupContributor
import com.example.petu.core.miniapp.ChannelSpec
import com.example.petu.core.miniapp.MiniApp
import com.example.petu.core.miniapp.MiniAppManifest
import com.example.petu.core.miniapp.ProfileRoute
import com.example.petu.core.miniapp.SettingsEntry
import com.example.petu.core.miniapp.WorkerRegistration
import com.example.petu.feature.finance.data.model.Category
import com.example.petu.feature.finance.data.model.label
import com.example.petu.feature.finance.domain.async.FinanceLocalAiScheduler
import com.example.petu.feature.finance.domain.service.FinanceBackupContributor
import com.example.petu.feature.finance.domain.split.FinanceSplitNetwork
import com.example.petu.feature.finance.domain.split.FinanceSplitSyncWorker
import com.example.petu.feature.finance.domain.split.NearbySharingService
import com.example.petu.feature.finance.ui.editor.FinanceTxnEditorScreen
import com.example.petu.feature.finance.ui.home.FinanceHomeScreen
import com.example.petu.feature.finance.ui.list.FinanceTransactionsScreen
import com.example.petu.feature.finance.ui.navigation.FinanceAccountsRoute
import com.example.petu.feature.finance.ui.navigation.FinanceAnalysisRulesRoute
import com.example.petu.feature.finance.ui.rules.FinanceAnalysisRulesScreen
import com.example.petu.feature.finance.ui.navigation.FinanceCapturedMessagesRoute
import com.example.petu.feature.finance.ui.navigation.FinanceHomeRoute
import com.example.petu.feature.finance.ui.navigation.FinancePeopleRoute
import com.example.petu.feature.finance.ui.navigation.FinanceSourcesRoute
import com.example.petu.feature.finance.ui.navigation.FinanceTransactionsRoute
import com.example.petu.feature.finance.ui.navigation.FinanceTxnEditorRoute
import com.example.petu.feature.finance.ui.settings.FinanceAccountsScreen
import com.example.petu.feature.finance.ui.settings.FinanceCapturedMessagesScreen
import com.example.petu.feature.finance.ui.settings.FinanceSourcesScreen
import com.example.petu.feature.finance.ui.sharing.FinancePeopleScreen
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class FinanceMiniApp @Inject constructor(
    financeBackupContributor: FinanceBackupContributor,
    private val splitNetwork: FinanceSplitNetwork,
    private val profiles: ProfileStore,
    @param:ApplicationContext private val context: Context,
) : MiniApp {
    private val foregroundScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var profileObserver: Job? = null

    override val manifest = MiniAppManifest(
        id = "finance",
        displayName = "Spends",
        icon = Icons.Filled.AccountBalanceWallet,
        accentColor = AppTints.Finance.accent,
        entryRoute = FinanceHomeRoute,
        order = 4,
    )

    override val dashboardCard: (@Composable (onOpenApp: () -> Unit) -> Unit) = {
        FinanceDashboardCard(onOpenApp = it)
    }

    override val settingsEntries = listOf(
        SettingsEntry(
            "Spends settings",
            "Accounts, capture and sharing",
            Icons.Filled.AccountBalanceWallet,
            FinanceSourcesRoute,
        ),
    )

    override val backupContributor: BackupContributor = financeBackupContributor

    override val notificationChannels = listOf(
        ChannelSpec(
            FinanceLocalAiScheduler.CHANNEL_ID,
            FinanceLocalAiScheduler.CHANNEL_NAME,
            NotificationManager.IMPORTANCE_DEFAULT,
            "Completion and failure notifications for local transaction analysis",
        ),
    )

    override val workers = listOf(
        WorkerRegistration(
            uniqueName = "finance.shared-expense-sync",
            request = {
                PeriodicWorkRequestBuilder<FinanceSplitSyncWorker>(15, TimeUnit.MINUTES)
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .build()
            },
            policy = ExistingPeriodicWorkPolicy.KEEP,
        ),
    )

    override fun onAppForegroundChanged(isForeground: Boolean) {
        if (isForeground) {
            splitNetwork.start()
            if (profileObserver?.isActive != true) {
                profileObserver = foregroundScope.launch {
                    profiles.profile.map { it.nearbyEnabled }.distinctUntilChanged().collect { enabled ->
                        NearbySharingService.updateFromVisibleActivity(context, enabled)
                    }
                }
            }
        } else {
            splitNetwork.stop()
            profileObserver?.cancel()
            profileObserver = null
        }
    }

    override fun NavGraphBuilder.registerNavGraph(navController: NavHostController) {
        composable<FinanceHomeRoute> {
            FinanceHomeScreen(
                onNavigateBack = { navController.popBackStack() },
                onNavigateToTransactions = { category ->
                    navController.navigate(FinanceTransactionsRoute(category))
                },
                onNavigateToEditor = { navController.navigate(FinanceTxnEditorRoute()) },
                onNavigateToEditTxn = { navController.navigate(FinanceTxnEditorRoute(it)) },
                onNavigateToSources = { navController.navigate(FinanceSourcesRoute) },
            )
        }
        composable<FinanceTransactionsRoute> { entry ->
            val route = entry.toRoute<FinanceTransactionsRoute>()
            val initialCategory = route.category?.let { raw ->
                Category.entries.firstOrNull { it.name == raw }?.label ?: raw
            }
            FinanceTransactionsScreen(
                onNavigateBack = { navController.popBackStack() },
                onNavigateToEditor = { navController.navigate(FinanceTxnEditorRoute(it)) },
                initialCategory = initialCategory,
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
                onViewAccounts = { navController.navigate(FinanceAccountsRoute) },
                onManagePeople = { navController.navigate(FinancePeopleRoute) },
                onViewAnalysisRules = { navController.navigate(FinanceAnalysisRulesRoute()) },
            )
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
