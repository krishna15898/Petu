package com.mrperfectlyfine.petu.feature.period.ui.period

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.mrperfectlyfine.petu.core.miniapp.DashboardWidgetSize
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import com.mrperfectlyfine.petu.core.designsystem.theme.AppTints
import com.mrperfectlyfine.petu.core.miniapp.BackupContributor
import com.mrperfectlyfine.petu.core.miniapp.MiniApp
import com.mrperfectlyfine.petu.core.miniapp.MiniAppManifest
import com.mrperfectlyfine.petu.core.miniapp.MiniAppPrompt
import com.mrperfectlyfine.petu.core.miniapp.SettingsEntry
import com.mrperfectlyfine.petu.feature.period.domain.service.PeriodBackupContributor
import com.mrperfectlyfine.petu.feature.period.domain.sharing.PERIOD_INVITATION_PATH
import com.mrperfectlyfine.petu.feature.period.ui.history.PeriodHistoryScreen
import com.mrperfectlyfine.petu.feature.period.ui.home.PeriodHomeScreen
import com.mrperfectlyfine.petu.feature.period.ui.navigation.PeriodHistoryRoute
import com.mrperfectlyfine.petu.feature.period.ui.navigation.PeriodHomeRoute
import com.mrperfectlyfine.petu.feature.period.ui.navigation.PeriodSettingsRoute
import com.mrperfectlyfine.petu.feature.period.ui.navigation.PeriodSymptomLogRoute
import com.mrperfectlyfine.petu.feature.period.ui.navigation.PeriodPartnerRoute
import com.mrperfectlyfine.petu.feature.period.ui.sharing.PeriodPartnerScreen
import com.mrperfectlyfine.petu.feature.period.ui.sharing.PeriodInvitationPrompt
import com.mrperfectlyfine.petu.core.sharing.ui.PeopleRoute
import com.mrperfectlyfine.petu.feature.period.ui.settings.PeriodSettingsContent
import com.mrperfectlyfine.petu.feature.period.ui.settings.PeriodSettingsScreen
import com.mrperfectlyfine.petu.feature.period.ui.symptom.SymptomLogScreen
import javax.inject.Inject
import javax.inject.Provider

class PeriodMiniApp @Inject constructor(
    private val periodBackupContributor: Provider<PeriodBackupContributor>,
) : MiniApp {

    override val manifest = MiniAppManifest(
        id = "period",
        displayName = "Period",
        icon = Icons.Filled.CalendarMonth,
        accentColor = AppTints.Period.accent,
        entryRoute = PeriodHomeRoute,
        order = 3,
    )

    override val dashboardCard: @Composable (DashboardWidgetSize, Modifier) -> Unit = { size, modifier ->
        PeriodDashboardCard(size, modifier)
    }

    override val appPrompt = MiniAppPrompt(PERIOD_INVITATION_PATH) { openFromNotification ->
        PeriodInvitationPrompt(openFromNotification)
    }

    override val settingsEntries = listOf(
        SettingsEntry(
            "Period settings",
            "Cycle preferences and partner sharing",
            Icons.Filled.CalendarMonth,
            PeriodSettingsRoute,
            content = { navigate ->
                PeriodSettingsContent(
                    onNavigateToPartner = { navigate(PeriodPartnerRoute) },
                )
            },
        ),
    )

    override val backupContributor: BackupContributor
        get() = periodBackupContributor.get()

    override fun NavGraphBuilder.registerNavGraph(navController: NavHostController) {
        composable<PeriodHomeRoute> {
            PeriodHomeScreen(
                onNavigateBack = { navController.popBackStack() },
                onNavigateToHistory = { navController.navigate(PeriodHistoryRoute) },
                onNavigateToSymptomLog = { date, openEditor ->
                    navController.navigate(PeriodSymptomLogRoute(date.toEpochDay(), openEditor = openEditor))
                },
                onNavigateToSettings = { navController.navigate(PeriodSettingsRoute) },
            )
        }

        composable<PeriodHistoryRoute> {
            PeriodHistoryScreen(
                onNavigateBack = { navController.popBackStack() },
            )
        }

        composable<PeriodSymptomLogRoute> {
            SymptomLogScreen(
                onNavigateBack = { navController.popBackStack() },
            )
        }

        composable<PeriodSettingsRoute> {
            PeriodSettingsScreen(
                onNavigateBack = { navController.popBackStack() },
                onNavigateToPartner = { navController.navigate(PeriodPartnerRoute) },
            )
        }

        composable<PeriodPartnerRoute> {
            PeriodPartnerScreen(
                onNavigateBack = { navController.popBackStack() },
                onNavigateToPeople = { navController.navigate(PeopleRoute) },
            )
        }
    }
}
