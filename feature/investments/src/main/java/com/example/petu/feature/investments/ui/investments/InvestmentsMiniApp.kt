package com.example.petu.feature.investments.ui.investments

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.TrendingUp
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
import com.example.petu.core.miniapp.WorkerRegistration
import com.example.petu.feature.investments.domain.service.InvestmentsBackupContributor
import com.example.petu.feature.investments.ui.editor.InstrumentEditorScreen
import com.example.petu.feature.investments.ui.editor.LiabilityEditorScreen
import com.example.petu.feature.investments.ui.home.InvestmentsHomeScreen
import com.example.petu.feature.investments.ui.navigation.InstrumentEditorRoute
import com.example.petu.feature.investments.ui.navigation.InvestmentsHomeRoute
import com.example.petu.feature.investments.ui.navigation.LiabilityEditorRoute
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

    /** No ingestion source exists yet (PR5) - nothing to schedule until then either (FD-accrual worker is PR3). */
    override val workers: List<WorkerRegistration> = emptyList()

    override val requiredPermissions: List<PermissionSpec> = emptyList()

    override fun NavGraphBuilder.registerNavGraph(navController: NavHostController) {
        composable<InvestmentsHomeRoute> {
            InvestmentsHomeScreen(
                onNavigateBack = { navController.popBackStack() },
                onNavigateToInstrumentEditor = { instrumentId -> navController.navigate(InstrumentEditorRoute(instrumentId)) },
                onNavigateToLiabilityEditor = { liabilityId -> navController.navigate(LiabilityEditorRoute(liabilityId)) },
            )
        }

        composable<InstrumentEditorRoute> { backStackEntry ->
            val route = backStackEntry.toRoute<InstrumentEditorRoute>()
            InstrumentEditorScreen(
                instrumentId = route.instrumentId,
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
    }
}
