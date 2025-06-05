package com.example.nutritrack.ui.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
// import androidx.navigation.compose.composable // Add if you have screens

// Placeholder for AppNavHost
@Composable
fun AppNavHost(navController: NavHostController) {
    NavHost(navController = navController, startDestination = ScreenRoutes.Capture.route) {
        // TODO: Define composable screens for each route
        // Example:
        // composable(ScreenRoutes.Capture.route) { /* CaptureScreen() */ }
        // composable(ScreenRoutes.Analysis.route) { /* AnalysisScreen() */ }
        // composable(ScreenRoutes.Log.route) { /* LogScreen() */ }
    }
}