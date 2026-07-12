package com.example.petu.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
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
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.core.net.toUri
import com.example.petu.ui.settings.ExportImportScreen
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Composable
fun AppNavHost() {
    val navController = rememberNavController()
    NavHost(
        navController = navController,
        startDestination = ScreenRoutes.HOME
    ) {
        composable(
            route = "${ScreenRoutes.ANALYSIS_ROUTE}?${ScreenRoutes.ANALYSIS_ARG_MEAL_ID}={${ScreenRoutes.ANALYSIS_ARG_MEAL_ID}}&${ScreenRoutes.ANALYSIS_ARG_URI}={${ScreenRoutes.ANALYSIS_ARG_URI}}&${ScreenRoutes.ANALYSIS_ARG_TEXT_RESULT}={${ScreenRoutes.ANALYSIS_ARG_TEXT_RESULT}}&${ScreenRoutes.ANALYSIS_ARG_SAVED_MEAL_JSON}={${ScreenRoutes.ANALYSIS_ARG_SAVED_MEAL_JSON}}",
            arguments = listOf(
                navArgument(ScreenRoutes.ANALYSIS_ARG_MEAL_ID) {
                    type = NavType.StringType
                    nullable = true
                },
                navArgument(ScreenRoutes.ANALYSIS_ARG_URI) {
                    type = NavType.StringType
                    nullable = true
                },
                navArgument(ScreenRoutes.ANALYSIS_ARG_TEXT_RESULT) {
                    type = NavType.StringType
                    nullable = true
                },
                navArgument(ScreenRoutes.ANALYSIS_ARG_SAVED_MEAL_JSON) {
                    type = NavType.StringType
                    nullable = true
                }
            )
        ) { backStackEntry ->
            val viewModel: AnalysisViewModel = hiltViewModel()
            val mealId = backStackEntry.arguments?.getString(ScreenRoutes.ANALYSIS_ARG_MEAL_ID)?.toLongOrNull()
            val savedMealJson = backStackEntry.arguments?.getString(ScreenRoutes.ANALYSIS_ARG_SAVED_MEAL_JSON)

            LaunchedEffect(mealId, savedMealJson) {
                savedMealJson?.let {
                    val decodedJson = URLDecoder.decode(it, StandardCharsets.UTF_8.name())
                    viewModel.loadSavedMeal(decodedJson)
                } ?: mealId?.let {
                    viewModel.loadLoggedMealById(it)
                }
            }

            AnalysisScreen(
                imageUriToAnalyze = backStackEntry.arguments?.getString(ScreenRoutes.ANALYSIS_ARG_URI)
                    ?.toUri(),
                onNavigateToLog = {
                    navController.navigate(ScreenRoutes.DAILY_ANALYSIS) {
                        popUpTo(ScreenRoutes.ANALYSIS_ROUTE) { inclusive = true }
                    }
                },
                onNavigateBack = {
                    navController.popBackStack()
                },
                viewModel = viewModel,
                textAnalysisResultJson = backStackEntry.arguments?.getString(ScreenRoutes.ANALYSIS_ARG_TEXT_RESULT)
            )
        }

        composable(ScreenRoutes.CAPTURE) {
            CaptureScreen(
                onImageAvailable = { uri ->
                    val encodedUri = URLEncoder.encode(uri.toString(), StandardCharsets.UTF_8.name())
                    navController.navigate("${ScreenRoutes.ANALYSIS_ROUTE}?${ScreenRoutes.ANALYSIS_ARG_URI}=$encodedUri")
                },
                onNavigateBack = {
                    navController.popBackStack()
                },
                onNavigateToTextInput = {
                    navController.navigate(ScreenRoutes.TEXT_INPUT)
                },
                onNavigateToSavedMeals = {
                    navController.navigate(ScreenRoutes.SAVED_MEALS)
                }
            )
        }

        composable(ScreenRoutes.DAILY_ANALYSIS) {
            DailyAnalysisScreen(
                onNavigateToCapture = {
                    navController.navigate(ScreenRoutes.CAPTURE) {
                        popUpTo(ScreenRoutes.CAPTURE) { inclusive = true }
                    }
                },
                onNavigateBack = {
                    navController.popBackStack()
                },
                onNavigateToMealDetail = { mealId ->
                    navController.navigate("${ScreenRoutes.ANALYSIS_ROUTE}?${ScreenRoutes.ANALYSIS_ARG_MEAL_ID}=$mealId")
                }
            )
        }

        composable(ScreenRoutes.EXPORT_IMPORT) {
            ExportImportScreen(
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
        }

        composable(ScreenRoutes.HOME) {
            DashboardScreen(
                onNavigateToCapture = { navController.navigate(ScreenRoutes.CAPTURE) },
                onNavigateToNutrition = { navController.navigate(ScreenRoutes.DAILY_ANALYSIS) },
                onNavigateToApps = { navController.navigate(ScreenRoutes.APPS) },
                onNavigateToSettings = { navController.navigate(ScreenRoutes.SETTINGS) }
            )
        }

        composable(ScreenRoutes.APPS) {
            AppsScreen(
                onNavigateToNutrition = { navController.navigate(ScreenRoutes.DAILY_ANALYSIS) },
                onNavigateToHome = {
                    navController.navigate(ScreenRoutes.HOME) {
                        popUpTo(ScreenRoutes.HOME) { inclusive = true }
                    }
                },
                onNavigateToSettings = { navController.navigate(ScreenRoutes.SETTINGS) }
            )
        }

        composable(ScreenRoutes.MODEL_SELECTION) {
            ModelSelectionScreen(
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
        }

        composable(ScreenRoutes.AI_PROVIDER_KEYS) {
            AiProviderKeysScreen(
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
        }

        composable(ScreenRoutes.NUTRITION_TARGETS) {
            NutritionTargetsScreen(
                onNavigateBack = {
                    navController.popBackStack()
                },
                onNavigateToTargetSetting = {
                    navController.navigate(ScreenRoutes.TARGET_SETTING)
                }
            )
        }

        composable(ScreenRoutes.SAVED_MEALS) {
            SavedMealsScreen(
                onNavigateBack = {
                    navController.popBackStack()
                },
                onNavigateToLog = {
                    navController.navigate(ScreenRoutes.DAILY_ANALYSIS) {
                        popUpTo(ScreenRoutes.SAVED_MEALS) { inclusive = true }
                    }
                },
                onNavigateToAnalysis = { savedMeal ->
                    val jsonString = Json.encodeToString(savedMeal)
                    val encodedJson = URLEncoder.encode(jsonString, StandardCharsets.UTF_8.name())
                    navController.navigate("${ScreenRoutes.ANALYSIS_ROUTE}?${ScreenRoutes.ANALYSIS_ARG_SAVED_MEAL_JSON}=$encodedJson")
                }
            )
        }

        composable(ScreenRoutes.SETTINGS) {
            SettingsScreen(
                onNavigateBack = {
                    navController.popBackStack()
                },
                onNavigateToModelSelection = {
                    navController.navigate(ScreenRoutes.MODEL_SELECTION)
                },
                onNavigateToAiProviderKeys = {
                    navController.navigate(ScreenRoutes.AI_PROVIDER_KEYS)
                },
                onNavigateToNutritionTargets = {
                    navController.navigate(ScreenRoutes.NUTRITION_TARGETS)
                },
                onNavigateToExportImport = {
                    navController.navigate(ScreenRoutes.EXPORT_IMPORT)
                },
                onNavigateToSavedMeals = {
                    navController.navigate(ScreenRoutes.SAVED_MEALS)
                }
            )
        }

        composable(ScreenRoutes.TARGET_SETTING) {
            TargetSettingScreen(
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
        }

        composable(ScreenRoutes.TEXT_INPUT) {
            TextInputScreen(
                onNavigateBack = { navController.popBackStack() },
                onAnalysisComplete = { jsonResult ->
                    // URL encode the result to ensure it's passed safely as a navigation argument
                    val encodedResult = URLEncoder.encode(jsonResult, StandardCharsets.UTF_8.name())
                    // Navigate to the same analysis screen, but pass the text result
                    navController.navigate("${ScreenRoutes.ANALYSIS_ROUTE}?${ScreenRoutes.ANALYSIS_ARG_TEXT_RESULT}=$encodedResult") {
                        // Pop the text input screen off the back stack
                        popUpTo(ScreenRoutes.TEXT_INPUT) { inclusive = true }
                    }
                }
            )
        }
    }
}
