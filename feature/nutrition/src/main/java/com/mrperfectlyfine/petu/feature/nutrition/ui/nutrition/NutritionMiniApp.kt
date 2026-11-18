package com.mrperfectlyfine.petu.feature.nutrition.ui.nutrition

import android.app.NotificationManager
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.mrperfectlyfine.petu.core.miniapp.DashboardWidgetSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.composable
import androidx.navigation.navDeepLink
import androidx.navigation.toRoute
import androidx.core.net.toUri
import com.mrperfectlyfine.petu.core.designsystem.theme.AppTints
import com.mrperfectlyfine.petu.core.miniapp.BackupContributor
import com.mrperfectlyfine.petu.core.miniapp.ChannelSpec
import com.mrperfectlyfine.petu.core.miniapp.MiniApp
import com.mrperfectlyfine.petu.core.miniapp.MiniAppManifest
import com.mrperfectlyfine.petu.core.miniapp.SettingsEntry
import com.mrperfectlyfine.petu.feature.nutrition.domain.async.GoogleHealthCleanupFeedback
import com.mrperfectlyfine.petu.feature.nutrition.domain.async.NutritionLocalAnalysisScheduler
import com.mrperfectlyfine.petu.feature.nutrition.domain.service.NutritionBackupContributor
import com.mrperfectlyfine.petu.feature.nutrition.ui.analysis.AnalysisScreen
import com.mrperfectlyfine.petu.feature.nutrition.ui.analysis.AnalysisViewModel
import com.mrperfectlyfine.petu.feature.nutrition.ui.analysis.DailyAnalysisScreen
import com.mrperfectlyfine.petu.feature.nutrition.ui.analysis.TargetSettingScreen
import com.mrperfectlyfine.petu.feature.nutrition.ui.capture.CaptureScreen
import com.mrperfectlyfine.petu.feature.nutrition.ui.capture.TextInputScreen
import com.mrperfectlyfine.petu.feature.nutrition.ui.navigation.AnalysisRoute
import com.mrperfectlyfine.petu.feature.nutrition.ui.navigation.CaptureRoute
import com.mrperfectlyfine.petu.feature.nutrition.ui.navigation.DailyAnalysisRoute
import com.mrperfectlyfine.petu.feature.nutrition.ui.navigation.NutritionSettingsRoute
import com.mrperfectlyfine.petu.feature.nutrition.ui.navigation.NutritionTargetsRoute
import com.mrperfectlyfine.petu.feature.nutrition.ui.navigation.SavedMealsRoute
import com.mrperfectlyfine.petu.feature.nutrition.ui.navigation.TargetSettingRoute
import com.mrperfectlyfine.petu.feature.nutrition.ui.navigation.TextInputRoute
import com.mrperfectlyfine.petu.feature.nutrition.ui.saved_meals.SavedMealsScreen
import com.mrperfectlyfine.petu.feature.nutrition.ui.settings.NutritionSettingsScreen
import com.mrperfectlyfine.petu.feature.nutrition.ui.settings.NutritionSettingsContent
import com.mrperfectlyfine.petu.feature.nutrition.ui.settings.NutritionTargetsScreen
import javax.inject.Inject
import javax.inject.Provider

class NutritionMiniApp @Inject constructor(
    private val nutritionBackupContributor: Provider<NutritionBackupContributor>,
    private val cleanupFeedback: Provider<GoogleHealthCleanupFeedback>,
) : MiniApp {

    override fun onAppForegroundChanged(isForeground: Boolean) {
        if (com.mrperfectlyfine.petu.core.integrations.googlehealth.GoogleHealthConfig.ENABLED)
            cleanupFeedback.get().onAppForegroundChanged(isForeground)
    }

    override val manifest = MiniAppManifest(
        id = "nutrition",
        displayName = "Nutrition",
        icon = Icons.Filled.Restaurant,
        accentColor = AppTints.Nutrition.accent,
        entryRoute = DailyAnalysisRoute,
        order = 0,
    )

    override val dashboardCard: @Composable (DashboardWidgetSize, Modifier) -> Unit = { size, modifier ->
        NutritionDashboardCard(size, modifier)
    }

    override val settingsEntries = listOf(
        SettingsEntry(
            "Nutrition settings",
            "Targets and favourite meals",
            Icons.Filled.Restaurant,
            NutritionSettingsRoute,
            content = { navigate ->
                NutritionSettingsContent(
                    onNavigateToTargets = { navigate(NutritionTargetsRoute) },
                    onNavigateToSavedMeals = { navigate(SavedMealsRoute) },
                )
            },
        ),
    )

    override val backupContributor: BackupContributor
        get() = nutritionBackupContributor.get()
    override val notificationChannels = listOf(
        ChannelSpec(
            NutritionLocalAnalysisScheduler.CHANNEL_ID,
            NutritionLocalAnalysisScheduler.CHANNEL_NAME,
            NotificationManager.IMPORTANCE_DEFAULT,
            "Completion and failure notifications for background meal analysis",
        ),
    )

    private companion object {
        const val GENERATED_TARGETS_RESULT = "nutrition_generated_target_goals"
        const val RETURN_TO_MEAL_DAY = "nutrition_return_to_meal_epoch_day"
    }

    override fun NavGraphBuilder.registerNavGraph(navController: NavHostController) {
        composable<AnalysisRoute>(
            deepLinks = listOf(navDeepLink<AnalysisRoute>(basePath = "petu://nutrition/meal")),
        ) { backStackEntry ->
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
                    val timestamp = viewModel.uiState.value.selectedDate ?: viewModel.uiState.value.timestamp
                    val hasDailyEntry = runCatching { navController.getBackStackEntry(DailyAnalysisRoute) }.isSuccess
                    navController.navigate(DailyAnalysisRoute) {
                        if (hasDailyEntry) popUpTo(DailyAnalysisRoute) { inclusive = false }
                        else popUpTo(AnalysisRoute::class) { inclusive = true }
                        launchSingleTop = true
                    }
                    timestamp?.let {
                        navController.getBackStackEntry(DailyAnalysisRoute).savedStateHandle[RETURN_TO_MEAL_DAY] =
                            java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toEpochDay()
                    }
                },
                onNavigateBack = {
                    navController.popBackStack()
                },
                onNavigateToToday = {
                    val hasDailyEntry = runCatching { navController.getBackStackEntry(DailyAnalysisRoute) }.isSuccess
                    navController.navigate(DailyAnalysisRoute) {
                        if (hasDailyEntry) popUpTo(DailyAnalysisRoute) { inclusive = true }
                        else popUpTo(AnalysisRoute::class) { inclusive = true }
                        launchSingleTop = true
                    }
                },
                viewModel = viewModel,
                textAnalysisResultJson = route.textResultJson
            )
        }

        composable<CaptureRoute> { backStackEntry ->
            val route = backStackEntry.toRoute<CaptureRoute>()
            CaptureScreen(
                onNavigateBack = {
                    navController.navigate(DailyAnalysisRoute) {
                        popUpTo(CaptureRoute::class) { inclusive = true }
                        launchSingleTop = true
                    }
                },
                onNavigateToTextInput = {
                    navController.navigate(TextInputRoute(route.selectedDateEpochDay))
                },
                onNavigateToSavedMeals = {
                    navController.navigate(SavedMealsRoute)
                },
                onTextAnalysisComplete = { jsonResult ->
                    navController.navigate(AnalysisRoute(textResultJson = jsonResult)) {
                        popUpTo(CaptureRoute::class) { inclusive = true }
                    }
                },
                onTextAnalysisQueued = {
                    navController.navigate(DailyAnalysisRoute) {
                        popUpTo(CaptureRoute::class) { inclusive = true }
                        launchSingleTop = true
                    }
                },
            )
        }

        composable<DailyAnalysisRoute> { entry ->
            val dailyViewModel = hiltViewModel<com.mrperfectlyfine.petu.feature.nutrition.ui.analysis.DailyAnalysisViewModel>()
            val returnedDay by entry.savedStateHandle.getStateFlow<Long?>(RETURN_TO_MEAL_DAY, null).collectAsStateWithLifecycle()
            LaunchedEffect(returnedDay) {
                returnedDay?.let {
                    dailyViewModel.selectDate(java.time.LocalDate.ofEpochDay(it))
                    entry.savedStateHandle[RETURN_TO_MEAL_DAY] = null
                }
            }
            DailyAnalysisScreen(
                viewModel = dailyViewModel,
                onNavigateToCapture = { selectedDate ->
                    navController.navigate(CaptureRoute(selectedDate.toEpochDay())) {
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
                onAnalysisQueued = {
                    val hasDailyEntry = runCatching { navController.getBackStackEntry(DailyAnalysisRoute) }.isSuccess
                    navController.navigate(DailyAnalysisRoute) {
                        if (hasDailyEntry) popUpTo(DailyAnalysisRoute) { inclusive = false }
                        else popUpTo(TextInputRoute::class) { inclusive = true }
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

        composable<NutritionTargetsRoute> { entry ->
            val generatedTargetsJson by entry.savedStateHandle
                .getStateFlow<String?>(GENERATED_TARGETS_RESULT, null).collectAsStateWithLifecycle()
            NutritionTargetsScreen(
                generatedTargetsJson = generatedTargetsJson,
                onGeneratedTargetsApplied = { entry.savedStateHandle[GENERATED_TARGETS_RESULT] = null },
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
                onGeneratedTargets = { returned ->
                    navController.previousBackStackEntry?.savedStateHandle?.set(GENERATED_TARGETS_RESULT, returned)
                    navController.popBackStack()
                },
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
