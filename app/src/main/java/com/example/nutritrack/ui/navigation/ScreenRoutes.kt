package com.example.nutritrack.ui.navigation

// Placeholder for ScreenRoutes
sealed class ScreenRoutes(val route: String) {
    object Capture : ScreenRoutes("capture_screen")
    object Analysis : ScreenRoutes("analysis_screen") // Potentially with arguments e.g., analysis_screen/{imageId}
    object Log : ScreenRoutes("log_screen")
    // TODO: Add other routes as needed
}