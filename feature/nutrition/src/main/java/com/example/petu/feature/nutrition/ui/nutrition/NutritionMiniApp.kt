package com.example.petu.feature.nutrition.ui.nutrition

import android.app.NotificationManager
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import androidx.core.net.toUri
import com.example.petu.core.designsystem.theme.AppTints
import com.example.petu.core.miniapp.BackupContributor
import com.example.petu.core.miniapp.ChannelSpec
import com.example.petu.core.miniapp.MiniApp
import com.example.petu.core.miniapp.MiniAppManifest
import com.example.petu.core.miniapp.SettingsEntry
import com.example.petu.feature.nutrition.domain.ai.background.NutritionAiNotifications
import com.example.petu.feature.nutrition.domain.ai.background.NutritionTextAnalysisScheduler
import com.example.petu.feature.nutrition.domain.service.NutritionBackupContributor
import com.example.petu.feature.nutrition.ui.analysis.AnalysisScreen
import com.example.petu.feature.nutrition.ui.analysis.AnalysisViewModel
import com.example.petu.feature.nutrition.ui.analysis.DailyAnalysisScreen
import com.example.petu.feature.nutrition.ui.analysis.TargetSettingScreen
import com.example.petu.feature.nutrition.ui.capture.CaptureScreen
import com.example.petu.feature.nutrition.ui.capture.TextInputScreen
import com.example.petu.feature.nutrition.ui.navigation.AnalysisRoute
import com.example.petu.feature.nutrition.ui.navigation.CaptureRoute
import com.example.petu.feature.nutrition.ui.navigation.DailyAnalysisRoute
import com.example.petu.feature.nutrition.ui.navigation.NutritionSettingsRoute
import com.example.petu.feature.nutrition.ui.navigation.NutritionTargetsRoute
import com.example.petu.feature.nutrition.ui.navigation.SavedMealsRoute
import com.example.petu.feature.nutrition.ui.navigation.TargetSettingRoute
import com.example.petu.feature.nutrition.ui.navigation.TextInputRoute
import com.example.petu.feature.nutrition.ui.saved_meals.SavedMealsScreen
import com.example.petu.feature.nutrition.ui.settings.NutritionSettingsScreen
import com.example.petu.feature.nutrition.ui.settings.NutritionTargetsScreen
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class NutritionMiniApp @Inject constructor(
    private val nutritionBackupContributor: NutritionBackupContributor,
    private val backgroundAnalysisScheduler: NutritionTextAnalysisScheduler,
) : MiniApp {
    private val backgroundScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override val manifest = MiniAppManifest(
        id = "nutrition",
        displayName = "Nutrition",
        icon = Icons.Filled.Restaurant,
        accentColor = AppTints.Nutrition.accent,
        entryRoute = DailyAnalysisRoute,
        order = 0,
    )

    override val dashboardCard: (@Composable (onOpenApp: () -> Unit) -> Unit) = { onOpenApp ->
        NutritionDashboardCard(onOpenApp = onOpenApp)
    }

    // Nutrition owns its settings via NutritionSettingsRoute, reached from within the mini
    // app itself - nothing is contributed to the shell's Settings hub. See PeriodMiniApp.
    override val settingsEntries: List<SettingsEntry> = emptyList()

    override val backupContributor: BackupContributor = nutritionBackupContributor

    override val notificationChannels = listOf(
        ChannelSpec(
            id = NutritionAiNotifications.CHANNEL_ID,
            name = NutritionAiNotifications.CHANNEL_NAME,
            importance = NutritionAiNotifications.CHANNEL_IMPORTANCE,
            description = "Completed background nutrition analysis",
        ),
        ChannelSpec(
            id = NutritionAiNotifications.PROCESSING_CHANNEL_ID,
            name = NutritionAiNotifications.PROCESSING_CHANNEL_NAME,
            importance = NutritionAiNotifications.PROCESSING_CHANNEL_IMPORTANCE,
            description = "Ongoing local meal analysis",
        ),
    )

    override fun onAppForegroundChanged(isForeground: Boolean) {
        if (isForeground) backgroundScope.launch { backgroundAnalysisScheduler.resumePending() }
    }

    override fun NavGraphBuilder.registerNavGraph(navController: NavHostController) {
        composable<AnalysisRoute> { backStackEntry ->
            val route = backStackEntry.toRoute<AnalysisRoute>()
            val viewModel: AnalysisViewModel = hiltViewModel()

            LaunchedEffect(route.mealId, route.savedMealId) {
                route.savedMealId?.let {
                    viewModel.loadSavedMealById(it)
                } ?: route.mealId?.let {
                    viewModel.loadLoggedMealById(it)
                }
            }

            AnalysisScreen(
                imageUriToAnalyze = route.imageUri?.toUri(),
                onNavigateToLog = {
                    navController.navigate(DailyAnalysisRoute) {
                        popUpTo(AnalysisRoute::class) { inclusive = true }
                    }
                },
                onNavigateBack = {
                    navController.popBackStack()
                },
                onDescribeInstead = {
                    navController.navigate(TextInputRoute(route.dateEpochDay)) {
                        popUpTo(AnalysisRoute::class) { inclusive = true }
                    }
                },
                viewModel = viewModel,
                textAnalysisResultJson = route.textResultJson,
                initialDateEpochDay = route.dateEpochDay,
            )
        }

        composable<CaptureRoute> { entry ->
            val route = entry.toRoute<CaptureRoute>()
            val analysisTimestamp = route.dateEpochDay?.let(::timestampForDate)
            CaptureScreen(
                onImageAvailable = { uri ->
                    navController.navigate(
                        AnalysisRoute(
                            imageUri = uri.toString(),
                            dateEpochDay = route.dateEpochDay,
                        ),
                    )
                },
                onNavigateBack = {
                    navController.navigate(DailyAnalysisRoute) {
                        popUpTo(CaptureRoute::class) { inclusive = true }
                        launchSingleTop = true
                    }
                },
                onNavigateToTextInput = {
                    navController.navigate(TextInputRoute(route.dateEpochDay))
                },
                onNavigateToSavedMeals = {
                    navController.navigate(SavedMealsRoute)
                },
                onTextAnalysisComplete = { jsonResult ->
                    navController.navigate(
                        AnalysisRoute(
                            textResultJson = jsonResult,
                            dateEpochDay = route.dateEpochDay,
                        ),
                    ) {
                        popUpTo(CaptureRoute::class) { inclusive = true }
                    }
                },
                onTextAnalysisQueued = {
                    navController.navigate(DailyAnalysisRoute) {
                        popUpTo(CaptureRoute::class) { inclusive = true }
                        launchSingleTop = true
                    }
                },
                analysisTimestamp = analysisTimestamp,
            )
        }

        composable<DailyAnalysisRoute> {
            DailyAnalysisScreen(
                onNavigateToCapture = { date ->
                    navController.navigate(CaptureRoute(date.toEpochDay())) {
                        popUpTo(CaptureRoute::class) { inclusive = true }
                    }
                },
                onNavigateBack = {
                    navController.popBackStack()
                },
                onNavigateToMealDetail = { mealId ->
                    navController.navigate(AnalysisRoute(mealId = mealId))
                },
                onNavigateToSettings = {
                    navController.navigate(NutritionSettingsRoute)
                }
            )
        }

        composable<TextInputRoute> { entry ->
            val route = entry.toRoute<TextInputRoute>()
            TextInputScreen(
                onNavigateBack = { navController.popBackStack() },
                onAnalysisComplete = { jsonResult ->
                    navController.navigate(
                        AnalysisRoute(
                            textResultJson = jsonResult,
                            dateEpochDay = route.dateEpochDay,
                        ),
                    ) {
                        popUpTo(TextInputRoute::class) { inclusive = true }
                    }
                },
                onAnalysisQueued = {
                    navController.navigate(DailyAnalysisRoute) {
                        popUpTo(TextInputRoute::class) { inclusive = true }
                        launchSingleTop = true
                    }
                },
                analysisTimestamp = route.dateEpochDay?.let(::timestampForDate),
            )
        }

        composable<SavedMealsRoute> {
            SavedMealsScreen(
                onNavigateBack = {
                    navController.popBackStack()
                },
                onNavigateToLog = {
                    navController.navigate(DailyAnalysisRoute) {
                        popUpTo(SavedMealsRoute::class) { inclusive = true }
                    }
                },
                onNavigateToAnalysis = { savedMeal ->
                    navController.navigate(AnalysisRoute(savedMealId = savedMeal.id))
                }
            )
        }

        composable<NutritionTargetsRoute> {
            NutritionTargetsScreen(
                onNavigateBack = {
                    navController.popBackStack()
                },
                onNavigateToTargetSetting = {
                    navController.navigate(TargetSettingRoute)
                }
            )
        }

        composable<TargetSettingRoute> {
            TargetSettingScreen(
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
        }

        composable<NutritionSettingsRoute> {
            NutritionSettingsScreen(
                onNavigateBack = {
                    navController.popBackStack()
                },
                onNavigateToTargets = {
                    navController.navigate(NutritionTargetsRoute)
                },
                onNavigateToSavedMeals = {
                    navController.navigate(SavedMealsRoute)
                }
            )
        }
    }
}


private fun timestampForDate(epochDay: Long): Long =
    LocalDate.ofEpochDay(epochDay)
        .atTime(LocalTime.now())
        .atZone(ZoneId.systemDefault())
        .toInstant()
        .toEpochMilli()
