package com.example.petu.feature.finance.ui.finance

import android.Manifest
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.runtime.Composable
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import com.example.petu.core.designsystem.theme.AppTints
import com.example.petu.core.miniapp.BackupContributor
import com.example.petu.core.miniapp.MiniApp
import com.example.petu.core.miniapp.MiniAppManifest
import com.example.petu.core.miniapp.PermissionSpec
import com.example.petu.core.miniapp.SettingsEntry
import com.example.petu.core.miniapp.SpecialAccess
import com.example.petu.core.miniapp.WorkerRegistration
import com.example.petu.feature.finance.domain.ingestion.FinanceIngestWorker
import com.example.petu.feature.finance.domain.ingestion.TransactionSource
import com.example.petu.feature.finance.domain.service.FinanceBackupContributor
import com.example.petu.feature.finance.ui.editor.FinanceTxnEditorScreen
import com.example.petu.feature.finance.ui.home.FinanceHomeScreen
import com.example.petu.feature.finance.ui.list.FinanceTransactionsScreen
import com.example.petu.feature.finance.ui.navigation.FinanceHomeRoute
import com.example.petu.feature.finance.ui.navigation.FinanceReviewQueueRoute
import com.example.petu.feature.finance.ui.navigation.FinanceSourcesRoute
import com.example.petu.feature.finance.ui.navigation.FinanceTransactionsRoute
import com.example.petu.feature.finance.ui.navigation.FinanceTxnEditorRoute
import com.example.petu.feature.finance.ui.review.ReviewQueueScreen
import com.example.petu.feature.finance.ui.settings.FinanceSourcesScreen
import java.util.concurrent.TimeUnit
import javax.inject.Inject

class FinanceMiniApp @Inject constructor(
    private val financeBackupContributor: FinanceBackupContributor,
    private val transactionSources: Set<@JvmSuppressWildcards TransactionSource>,
) : MiniApp {

    override val manifest = MiniAppManifest(
        id = "finance",
        displayName = "Spends",
        icon = Icons.Filled.AccountBalanceWallet,
        accentColor = AppTints.Finance.accent,
        entryRoute = FinanceHomeRoute,
        order = 4,
    )

    override val dashboardCard: (@Composable (onOpenApp: () -> Unit) -> Unit) = { onOpenApp ->
        FinanceDashboardCard(onOpenApp = onOpenApp)
    }

    override val settingsEntries: List<SettingsEntry> = emptyList()

    override val backupContributor: BackupContributor = financeBackupContributor

    /**
     * Only registered when at least one bound [TransactionSource] can actually
     * backfill() something - i.e. only in the "petuFull" flavor, where
     * `SmsInboxSource` exists. In "play", [transactionSources] is empty (see
     * `TransactionSourceModule`), and a periodic wakeup that would always no-op isn't
     * worth scheduling.
     */
    override val workers: List<WorkerRegistration> = if (transactionSources.isNotEmpty()) {
        listOf(
            WorkerRegistration(
                uniqueName = "finance.ingest-scan",
                request = { PeriodicWorkRequestBuilder<FinanceIngestWorker>(6, TimeUnit.HOURS).build() },
                policy = ExistingPeriodicWorkPolicy.KEEP,
            ),
        )
    } else {
        emptyList()
    }

    override val requiredPermissions: List<PermissionSpec> = buildList {
        add(
            PermissionSpec(
                permission = Manifest.permission.POST_NOTIFICATIONS,
                rationale = "So Spends can let you know when a captured transaction needs review.",
            ),
        )
        add(
            PermissionSpec(
                permission = null,
                specialAccess = SpecialAccess.NOTIFICATION_LISTENER,
                rationale = "So Spends can automatically capture transactions from your bank/UPI app and SMS notifications.",
            ),
        )
        // Only declared (and only in the manifest) in the petuFull flavor - see TransactionSourceModule.
        if (transactionSources.isNotEmpty()) {
            add(
                PermissionSpec(
                    permission = Manifest.permission.READ_SMS,
                    rationale = "So Spends can scan your SMS inbox for transactions, including your full history.",
                ),
            )
        }
    }

    override fun NavGraphBuilder.registerNavGraph(navController: NavHostController) {
        composable<FinanceHomeRoute> {
            FinanceHomeScreen(
                onNavigateBack = { navController.popBackStack() },
                onNavigateToTransactions = { navController.navigate(FinanceTransactionsRoute) },
                onNavigateToEditor = { navController.navigate(FinanceTxnEditorRoute()) },
                onNavigateToReviewQueue = { navController.navigate(FinanceReviewQueueRoute) },
                onNavigateToSources = { navController.navigate(FinanceSourcesRoute) },
            )
        }

        composable<FinanceTransactionsRoute> {
            FinanceTransactionsScreen(
                onNavigateBack = { navController.popBackStack() },
                onNavigateToEditor = { txnId -> navController.navigate(FinanceTxnEditorRoute(txnId)) },
            )
        }

        composable<FinanceTxnEditorRoute> { backStackEntry ->
            val route = backStackEntry.toRoute<FinanceTxnEditorRoute>()
            FinanceTxnEditorScreen(
                txnId = route.txnId,
                onNavigateBack = { navController.popBackStack() },
            )
        }

        composable<FinanceReviewQueueRoute> {
            ReviewQueueScreen(
                onNavigateBack = { navController.popBackStack() },
                onNavigateToNewTxn = { navController.navigate(FinanceTxnEditorRoute()) },
            )
        }

        composable<FinanceSourcesRoute> {
            FinanceSourcesScreen(
                onNavigateBack = { navController.popBackStack() },
            )
        }
    }
}
