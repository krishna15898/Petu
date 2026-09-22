package com.example.petu.feature.nutrition.ui.nutrition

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
import com.example.petu.core.miniapp.ModelSelectionRoute
import com.example.petu.core.miniapp.MiniApp
import com.example.petu.core.miniapp.MiniAppManifest
import com.example.petu.core.miniapp.SettingsEntry
import com.example.petu.feature.nutrition.data.model.MealAnalysisStatus
import com.example.petu.feature.nutrition.domain.ai.NutritionAiNotifications
import com.example.petu.feature.nutrition.domain.ai.NutritionAnalysisScheduler
import com.example.petu.feature.nutrition.domain.repository.MealLogger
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
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class NutritionMiniApp @Inject constructor(
    private val nutritionBackupContributor: NutritionBackupContributor,
    private val mealLogger: MealLogger,
    private val analysisScheduler: NutritionAnalysisScheduler,
) : MiniApp {
    private val foregroundScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var pendingObserver: Job? = null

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
            description = NutritionAiNotifications.CHANNEL_DESCRIPTION,
        ),
    )

    override fun onAppForegroundChanged(isForeground: Boolean) {
        if (isForeground) {
            if (pendingObserver?.isActive != true) {
                pendingObserver = foregroundScope.launch {
                    mealLogger.getAllMeals()
                        .map { meals ->
                            meals.filter { it.analysisStatus == MealAnalysisStatus.PENDING }.map { it.id }.sorted()
                        }
                        .distinctUntilChanged()
                        .collect { ids -> ids.forEach(analysisScheduler::enqueue) }
                }
            }
        } else {
            pendingObserver?.cancel()
            pendingObserver = null
        }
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
                viewModel = viewModel,
                textAnalysisResultJson = route.textResultJson
            )
        }

        composable<CaptureRoute> {
            CaptureScreen(
                onImageAvailable = { uri ->
                    navController.navigate(AnalysisRoute(imageUri = uri.toString()))
                },
                onNavigateBack = {
                    navController.navigate(DailyAnalysisRoute) {
                        popUpTo(CaptureRoute) { inclusive = true }
                        launchSingleTop = true
                    }
                },
                onNavigateToTextInput = {
                    navController.navigate(TextInputRoute)
                },
                onNavigateToSavedMeals = {
                    navController.navigate(SavedMealsRoute)
                },
                onTextAnalysisComplete = { jsonResult ->
                    navController.navigate(AnalysisRoute(textResultJson = jsonResult)) {
                        popUpTo(CaptureRoute::class) { inclusive = true }
                    }
                },
                onPendingMealQueued = {
                    navController.navigate(DailyAnalysisRoute) {
                        popUpTo(CaptureRoute::class) { inclusive = true }
                        launchSingleTop = true
                    }
                },
            )
        }

        composable<DailyAnalysisRoute> {
            DailyAnalysisScreen(
                onNavigateToCapture = {
                    navController.navigate(CaptureRoute) {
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

        composable<TextInputRoute> {
            TextInputScreen(
                onNavigateBack = { navController.popBackStack() },
                onAnalysisComplete = { jsonResult ->
                    navController.navigate(AnalysisRoute(textResultJson = jsonResult)) {
                        popUpTo(TextInputRoute::class) { inclusive = true }
                    }
                },
                onPendingMealQueued = {
                    navController.navigate(DailyAnalysisRoute) {
                        popUpTo(TextInputRoute::class) { inclusive = true }
                        launchSingleTop = true
                    }
                },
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
