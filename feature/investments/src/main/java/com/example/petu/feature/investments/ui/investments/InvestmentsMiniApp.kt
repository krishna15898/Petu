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
import com.example.petu.core.miniapp.BackupContributor
import com.example.petu.core.miniapp.MiniApp
import com.example.petu.core.miniapp.MiniAppManifest
import com.example.petu.core.miniapp.PermissionSpec
import com.example.petu.core.miniapp.SettingsEntry
import com.example.petu.core.miniapp.SpecialAccess
import com.example.petu.core.miniapp.WorkerRegistration
import com.example.petu.feature.investments.data.model.InstrumentType
import com.example.petu.feature.investments.domain.service.InvestmentsBackupContributor
import com.example.petu.feature.investments.ui.editor.InstrumentEditorScreen
import com.example.petu.feature.investments.ui.editor.LiabilityEditorScreen
import com.example.petu.feature.investments.ui.home.InvestmentsHomeScreen
import com.example.petu.feature.investments.ui.navigation.InstrumentEditorRoute
import com.example.petu.feature.investments.ui.navigation.InvestmentsHomeRoute
import com.example.petu.feature.investments.ui.navigation.InvestmentsPendingMatchesRoute
import com.example.petu.feature.investments.ui.navigation.InvestmentsSourcesRoute
import com.example.petu.feature.investments.ui.navigation.LiabilityEditorRoute
import com.example.petu.feature.investments.ui.pending.InvestmentsPendingMatchesScreen
import com.example.petu.feature.investments.ui.pending.PendingMatchItem
import com.example.petu.feature.investments.ui.settings.InvestmentsSourcesScreen
import com.example.petu.feature.investments.worker.FdAccrualWorker
import java.util.concurrent.TimeUnit
import javax.inject.Inject

class InvestmentsMiniApp @Inject constructor(
    private val investmentsBackupContributor: InvestmentsBackupContributor,
) : MiniApp {

    override val manifest = MiniAppManifest(
        id = "investments",
        displayName = "Net Worth",
        icon = Icons.Filled.TrendingUp,
        accentColor = AppTints.Investments.accent,
        entryRoute = InvestmentsHomeRoute,
        order = 5,
    )

    override val dashboardCard: (@Composable (onOpenApp: () -> Unit) -> Unit) = { onOpenApp ->
        InvestmentsDashboardCard(onOpenApp = onOpenApp)
    }

    override val settingsEntries: List<SettingsEntry> = emptyList()

    override val backupContributor: BackupContributor = investmentsBackupContributor

    override val workers: List<WorkerRegistration> = listOf(
        WorkerRegistration(
            uniqueName = "investments.fd-accrual",
            request = { PeriodicWorkRequestBuilder<FdAccrualWorker>(1, TimeUnit.DAYS).build() },
            policy = ExistingPeriodicWorkPolicy.KEEP,
        ),
    )

    override val requiredPermissions: List<PermissionSpec> = listOf(
        PermissionSpec(
            permission = null,
            specialAccess = SpecialAccess.NOTIFICATION_LISTENER,
            rationale = "So Net Worth can automatically capture balance and purchase updates from your bank/broker notifications and SMS.",
        ),
    )

    override fun NavGraphBuilder.registerNavGraph(navController: NavHostController) {
        composable<InvestmentsHomeRoute> {
            InvestmentsHomeScreen(
                onNavigateBack = { navController.popBackStack() },
                onNavigateToInstrumentEditor = { instrumentId -> navController.navigate(InstrumentEditorRoute(instrumentId)) },
                onNavigateToLiabilityEditor = { liabilityId -> navController.navigate(LiabilityEditorRoute(liabilityId)) },
                onNavigateToPendingMatches = { navController.navigate(InvestmentsPendingMatchesRoute) },
                onNavigateToSources = { navController.navigate(InvestmentsSourcesRoute) },
            )
        }

        composable<InstrumentEditorRoute> { backStackEntry ->
            val route = backStackEntry.toRoute<InstrumentEditorRoute>()
            InstrumentEditorScreen(
                instrumentId = route.instrumentId,
                prefillType = route.prefillType?.let(InstrumentType::valueOf),
                prefillIdentifier = route.prefillIdentifier,
                prefillAmountMinor = route.prefillAmountMinor,
                prefillCapturedMessageId = route.prefillCapturedMessageId,
                onNavigateBack = { navController.popBackStack() },
            )
        }

        composable<LiabilityEditorRoute> { backStackEntry ->
            val route = backStackEntry.toRoute<LiabilityEditorRoute>()
            LiabilityEditorScreen(
                liabilityId = route.liabilityId,
                onNavigateBack = { navController.popBackStack() },
            )
        }

        composable<InvestmentsPendingMatchesRoute> {
            InvestmentsPendingMatchesScreen(
                onNavigateBack = { navController.popBackStack() },
                onNavigateToAddAsNew = { item: PendingMatchItem ->
                    val purchase = item.parsed
                    navController.navigate(
                        InstrumentEditorRoute(
                            prefillType = purchase?.instrumentTypeHint?.name,
                            prefillIdentifier = purchase?.identifierRaw,
                            prefillAmountMinor = purchase?.amountMinor,
                            prefillCapturedMessageId = item.record.id,
                        ),
                    )
                },
            )
        }

        composable<InvestmentsSourcesRoute> {
            InvestmentsSourcesScreen(
                onNavigateBack = { navController.popBackStack() },
            )
        }
    }
}
