package com.example.nutritrack.ui.navigation

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.nutritrack.ui.capture.CaptureScreen
import com.example.nutritrack.ui.analysis.AnalysisScreen
import com.example.nutritrack.ui.home.HomeScreen
import com.example.nutritrack.ui.log.LogScreen
import com.example.nutritrack.ui.settings.ModelSelectionScreen
import com.example.nutritrack.ui.settings.NutritionTargetsScreen
import com.example.nutritrack.ui.settings.SettingsScreen
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

@Composable
fun AppNavHost() {
    val navController = rememberNavController()
    NavHost(
        navController = navController,
        startDestination = ScreenRoutes.HOME

    ) {
        composable(
            route = "${ScreenRoutes.ANALYSIS_ROUTE}/{${ScreenRoutes.ANALYSIS_ARG_URI}}",
            arguments = listOf(navArgument(ScreenRoutes.ANALYSIS_ARG_URI) { type = NavType.StringType })
        ) { backStackEntry ->
            val imageUriString = backStackEntry.arguments?.getString(ScreenRoutes.ANALYSIS_ARG_URI)
            AnalysisScreen(
                imageUri = Uri.parse(imageUriString),
                onNavigateToLog = {
                    navController.navigate(ScreenRoutes.LOG) {
                        popUpTo(ScreenRoutes.ANALYSIS_ROUTE) {
                            inclusive = true
                        }
                    }
                },
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
        }

        composable(ScreenRoutes.CAPTURE) {
            CaptureScreen(
                onImageCaptured = { uri ->
                    val encodedUri = URLEncoder.encode(uri.toString(), StandardCharsets.UTF_8.name())
                    navController.navigate("${ScreenRoutes.ANALYSIS_ROUTE}/$encodedUri")
                },
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
        }

        composable(ScreenRoutes.HOME) {
            HomeScreen(
                onNavigateToCapture = { navController.navigate(ScreenRoutes.CAPTURE) },
                onNavigateToLog = { navController.navigate(ScreenRoutes.LOG) },
                onNavigateToSettings = { navController.navigate(ScreenRoutes.SETTINGS) }
            )
        }

        composable(ScreenRoutes.LOG) {
            LogScreen(
                onNavigateToCapture = {
                    navController.navigate(ScreenRoutes.CAPTURE) {
                        popUpTo(ScreenRoutes.CAPTURE) { inclusive = true }
                    }
                },
                onNavigateBack = {
                    navController.popBackStack()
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
                // Add the new navigation action
                onNavigateToNutritionTargets = {
                    navController.navigate(ScreenRoutes.NUTRITION_TARGETS)
                }
            )
        }

        composable(ScreenRoutes.MODEL_SELECTION) {
            ModelSelectionScreen(
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
        }

        // Add the composable for the new screen
        composable(ScreenRoutes.NUTRITION_TARGETS) {
            NutritionTargetsScreen(
                onNavigateBack = {
                    navController.popBackStack()
                }
            )
        }
    }
}