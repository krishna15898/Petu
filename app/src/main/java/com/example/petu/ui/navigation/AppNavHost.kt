package com.example.petu.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.petu.ui.analysis.AnalysisScreen
import com.example.petu.ui.analysis.AnalysisViewModel
import com.example.petu.ui.apps.AppsScreen
import com.example.petu.ui.capture.CaptureScreen
import com.example.petu.ui.capture.TextInputScreen
import com.example.petu.ui.dashboard.DashboardScreen
import com.example.petu.ui.analysis.DailyAnalysisScreen
import com.example.petu.ui.analysis.TargetSettingScreen
import com.example.petu.ui.saved_meals.SavedMealsScreen
import com.example.petu.ui.settings.AiProviderKeysScreen
import com.example.petu.ui.settings.ModelSelectionScreen
import com.example.petu.ui.settings.NutritionTargetsScreen
import com.example.petu.ui.settings.SettingsScreen
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.core.net.toUri
import com.example.petu.ui.settings.ExportImportScreen

@Composable
fun AppNavHost() {
    val navController = rememberNavController()
    NavHost(
        navController = navController,
        startDestination = HomeRoute
    ) {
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
                    navController.popBackStack()
                },
                onNavigateToTextInput = {
                    navController.navigate(TextInputRoute)
                },
                onNavigateToSavedMeals = {
                    navController.navigate(SavedMealsRoute)
                }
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
                }
            )
        }

        composable<ExportImportRoute> {
            ExportImportScreen(
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
        }

        composable<HomeRoute> {
            DashboardScreen(
                onNavigateToCapture = { navController.navigate(CaptureRoute) },
                onNavigateToNutrition = { navController.navigate(DailyAnalysisRoute) },
                onNavigateToApps = { navController.navigate(AppsRoute) },
                onNavigateToSettings = { navController.navigate(SettingsRoute) }
            )
        }

        composable<AppsRoute> {
            AppsScreen(
                onNavigateToNutrition = { navController.navigate(DailyAnalysisRoute) },
                onNavigateToHome = {
                    navController.navigate(HomeRoute) {
                        popUpTo(HomeRoute::class) { inclusive = true }
                    }
                },
                onNavigateToSettings = { navController.navigate(SettingsRoute) }
            )
        }

        composable<ModelSelectionRoute> {
            ModelSelectionScreen(
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
        }

        composable<AiProviderKeysRoute> {
            AiProviderKeysScreen(
                onNavigateBack = {
                    navController.popBackStack()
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

        composable<SettingsRoute> {
            SettingsScreen(
                onNavigateBack = {
                    navController.popBackStack()
                },
                onNavigateToModelSelection = {
                    navController.navigate(ModelSelectionRoute)
                },
                onNavigateToAiProviderKeys = {
                    navController.navigate(AiProviderKeysRoute)
                },
                onNavigateToNutritionTargets = {
                    navController.navigate(NutritionTargetsRoute)
                },
                onNavigateToExportImport = {
                    navController.navigate(ExportImportRoute)
                },
                onNavigateToSavedMeals = {
                    navController.navigate(SavedMealsRoute)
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

        composable<TextInputRoute> {
            TextInputScreen(
                onNavigateBack = { navController.popBackStack() },
                onAnalysisComplete = { jsonResult ->
                    navController.navigate(AnalysisRoute(textResultJson = jsonResult)) {
                        popUpTo(TextInputRoute::class) { inclusive = true }
                    }
                }
            )
        }
    }
}
