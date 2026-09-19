package com.example.petu.feature.finance.ui.finance

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.runtime.Composable
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.example.petu.core.designsystem.theme.AppTints
import com.example.petu.core.miniapp.BackupContributor
import com.example.petu.core.miniapp.MiniApp
import com.example.petu.core.miniapp.MiniAppManifest
import com.example.petu.core.miniapp.PermissionSpec
import com.example.petu.core.miniapp.SettingsEntry
import com.example.petu.core.miniapp.SpecialAccess
import com.example.petu.core.miniapp.WorkerRegistration
import com.example.petu.feature.finance.domain.service.FinanceBackupContributor
import com.example.petu.feature.finance.ui.editor.FinanceTxnEditorScreen
import com.example.petu.feature.finance.ui.home.FinanceHomeScreen
import com.example.petu.feature.finance.ui.list.FinanceTransactionsScreen
import com.example.petu.feature.finance.ui.navigation.FinanceHomeRoute
import com.example.petu.feature.finance.ui.navigation.FinanceSourcesRoute
import com.example.petu.feature.finance.ui.navigation.FinanceTransactionsRoute
import com.example.petu.feature.finance.ui.navigation.FinanceTxnEditorRoute
import com.example.petu.feature.finance.ui.navigation.FinancePeopleRoute
import com.example.petu.feature.finance.ui.navigation.FinanceProfileRoute
import com.example.petu.feature.finance.ui.settings.FinanceSourcesScreen
import com.example.petu.feature.finance.ui.sharing.FinancePeopleScreen
import com.example.petu.feature.finance.ui.sharing.FinanceProfileScreen
import javax.inject.Inject

class FinanceMiniApp @Inject constructor(
    financeBackupContributor: FinanceBackupContributor,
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

    /** No backfill-capable source exists (Play-only, notification listener has no history) - nothing to schedule. */
    override val workers: List<WorkerRegistration> = emptyList()

    // No POST_NOTIFICATIONS here - nothing in this module ever posts a system
    // notification (it was requested for the now-removed review queue's planned
    // "needs review" alert, which was never actually built).
    override val requiredPermissions: List<PermissionSpec> = listOf(
        PermissionSpec(
            permission = null,
            specialAccess = SpecialAccess.NOTIFICATION_LISTENER,
            rationale = "So Spends can automatically capture transactions from your bank/UPI apps and message notifications.",
        ),
    )

    override fun NavGraphBuilder.registerNavGraph(navController: NavHostController) {
        composable<FinanceHomeRoute> {
            FinanceHomeScreen(
                onNavigateBack = { navController.popBackStack() },
                onNavigateToTransactions = { navController.navigate(FinanceTransactionsRoute) },
                onNavigateToEditor = { navController.navigate(FinanceTxnEditorRoute()) },
                onNavigateToEditTxn = { txnId -> navController.navigate(FinanceTxnEditorRoute(txnId)) },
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
                onManagePeople = { navController.navigate(FinancePeopleRoute) },
            )
        }

        composable<FinanceSourcesRoute> {
            FinanceSourcesScreen(
                onNavigateBack = { navController.popBackStack() },
            )
        }

        composable<FinancePeopleRoute> {
            FinancePeopleScreen(
                onNavigateBack = { navController.popBackStack() },
                onEditProfile = { navController.navigate(FinanceProfileRoute) },
            )
        }

        composable<FinanceProfileRoute> {
            FinanceProfileScreen(
                onNavigateBack = { navController.popBackStack() },
            )
        }
    }
}
