package com.example.petu.feature.investments.ui.investments

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.runtime.Composable
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import com.example.petu.core.designsystem.theme.AppTints
import com.example.petu.core.miniapp.*
import com.example.petu.feature.investments.data.model.InstrumentType
import com.example.petu.feature.investments.domain.service.InvestmentsBackupContributor
import com.example.petu.feature.investments.ui.editor.InstrumentEditorScreen
import com.example.petu.feature.investments.ui.editor.LiabilityEditorScreen
import com.example.petu.feature.investments.ui.home.InvestmentsHomeScreen
import com.example.petu.feature.investments.ui.navigation.*
import com.example.petu.feature.investments.ui.pending.InvestmentsPendingMatchesScreen
import com.example.petu.feature.investments.ui.pending.PendingMatchItem
import com.example.petu.feature.investments.ui.settings.InvestmentsSourcesScreen
import com.example.petu.feature.investments.worker.FdAccrualWorker
import java.util.concurrent.TimeUnit
import javax.inject.Inject

class InvestmentsMiniApp @Inject constructor(private val investmentsBackupContributor: InvestmentsBackupContributor) : MiniApp {
    override val manifest = MiniAppManifest(
        id = "investments", displayName = "Net Worth", icon = Icons.Filled.TrendingUp,
        accentColor = AppTints.Investments.accent, entryRoute = InvestmentsHomeRoute, order = 5, visibleInShell = false,
    )
    override val dashboardCard: (@Composable (onOpenApp: () -> Unit) -> Unit) = { InvestmentsDashboardCard(onOpenApp = it) }
    override val settingsEntries: List<SettingsEntry> = emptyList()
    override val backupContributor: BackupContributor = investmentsBackupContributor
    override val workers = listOf(WorkerRegistration("investments.fd-accrual",
        { PeriodicWorkRequestBuilder<FdAccrualWorker>(1, TimeUnit.DAYS).build() }, ExistingPeriodicWorkPolicy.KEEP))

    override fun NavGraphBuilder.registerNavGraph(navController: NavHostController) {
        composable<InvestmentsHomeRoute> {
            InvestmentsHomeScreen(
                onNavigateBack = { navController.popBackStack() },
                onNavigateToInstrumentEditor = { navController.navigate(InstrumentEditorRoute(it)) },
                onNavigateToLiabilityEditor = { navController.navigate(LiabilityEditorRoute(it)) },
                onNavigateToPendingMatches = { navController.navigate(InvestmentsPendingMatchesRoute) },
                onNavigateToSources = { navController.navigate(InvestmentsSourcesRoute) },
            )
        }
        composable<InstrumentEditorRoute> { entry ->
            val route = entry.toRoute<InstrumentEditorRoute>()
            InstrumentEditorScreen(
                instrumentId = route.instrumentId,
                prefillType = route.prefillType?.let(InstrumentType::valueOf),
                prefillIdentifier = route.prefillIdentifier,
                prefillAmountMinor = route.prefillAmountMinor,
                prefillCapturedMessageId = route.prefillCapturedMessageId,
                onNavigateBack = { navController.popBackStack() },
            )
        }
        composable<LiabilityEditorRoute> { entry ->
            val route = entry.toRoute<LiabilityEditorRoute>()
            LiabilityEditorScreen(liabilityId = route.liabilityId, onNavigateBack = { navController.popBackStack() })
        }
        composable<InvestmentsPendingMatchesRoute> {
            InvestmentsPendingMatchesScreen(
                onNavigateBack = { navController.popBackStack() },
                onNavigateToAddAsNew = { item: PendingMatchItem ->
                    val purchase = item.parsed
                    navController.navigate(InstrumentEditorRoute(
                        prefillType = purchase?.instrumentTypeHint?.name,
                        prefillIdentifier = purchase?.identifierRaw,
                        prefillAmountMinor = purchase?.amountMinor,
                        prefillCapturedMessageId = item.record.id,
                    ))
                },
            )
        }
        composable<InvestmentsSourcesRoute> { InvestmentsSourcesScreen(onNavigateBack = { navController.popBackStack() }) }
    }
}
