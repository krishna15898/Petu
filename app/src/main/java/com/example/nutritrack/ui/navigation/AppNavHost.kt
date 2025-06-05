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
import com.example.nutritrack.ui.log.LogScreen
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

@Composable
fun AppNavHost() {
    val navController = rememberNavController()
    NavHost(
        navController = navController,
        startDestination = ScreenRoutes.CAPTURE
    ) {
        composable(ScreenRoutes.CAPTURE) {
            CaptureScreen(
                onImageCaptured = { uri ->
                    // URL-encode the URI string to handle special characters safely
                    val encodedUri = URLEncoder.encode(uri.toString(), StandardCharsets.UTF_8.name())
                    navController.navigate("${ScreenRoutes.ANALYSIS}/$encodedUri")
                },
                onNavigateToLog = { navController.navigate(ScreenRoutes.LOG) }
            )
        }
        // Update the analysis route to accept an argument
        composable(
            route = "${ScreenRoutes.ANALYSIS}/{imageUri}",
            arguments = listOf(navArgument("imageUri") { type = NavType.StringType })
        ) { backStackEntry ->
            val imageUriString = backStackEntry.arguments?.getString("imageUri")
            AnalysisScreen(
                imageUri = Uri.parse(imageUriString),
                onNavigateToLog = {
                    navController.navigate(ScreenRoutes.LOG) { popUpTo(ScreenRoutes.CAPTURE) }
                }
            )
        }
        composable(ScreenRoutes.LOG) {
            // ... (LogScreen composable remains the same)
        }
    }
}