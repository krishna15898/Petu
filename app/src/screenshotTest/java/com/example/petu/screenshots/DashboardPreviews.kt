package com.example.petu.screenshots

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.example.petu.core.designsystem.theme.PetuTheme
import com.example.petu.ui.apps.AppsScreen
import com.example.petu.ui.dashboard.DashboardContent
import com.example.petu.ui.dashboard.DashboardUiState
import com.example.petu.ui.dashboard.NutritionSummary
import java.time.LocalDate

// Pinned sample state so screenshots are deterministic run-to-run.
private val sampleState = DashboardUiState(
    today = LocalDate.of(2026, 7, 6),
    nutrition = NutritionSummary(consumedKcal = 1420, targetKcal = 2200),
)

private const val PHONE = "spec:width=412dp,height=917dp,dpi=440"

@Preview(name = "Dashboard", device = PHONE, showBackground = true)
@Composable
fun DashboardPreview() {
    PetuTheme(darkTheme = false) {
        DashboardContent(
            uiState = sampleState,
            onNavigateToCapture = {},
            onNavigateToNutrition = {},
            onNavigateToApps = {},
            onNavigateToSettings = {},
        )
    }
}

@Preview(name = "Dashboard empty day", device = PHONE, showBackground = true)
@Composable
fun DashboardEmptyPreview() {
    PetuTheme(darkTheme = false) {
        DashboardContent(
            uiState = DashboardUiState(
                today = LocalDate.of(2026, 7, 6),
                nutrition = NutritionSummary(consumedKcal = 0, targetKcal = 2200),
            ),
            onNavigateToCapture = {},
            onNavigateToNutrition = {},
            onNavigateToApps = {},
            onNavigateToSettings = {},
        )
    }
}

@Preview(name = "Apps", device = PHONE, showBackground = true)
@Composable
fun AppsPreview() {
    PetuTheme(darkTheme = false) {
        AppsScreen(
            onNavigateToNutrition = {},
            onNavigateToHome = {},
            onNavigateToSettings = {},
        )
    }
}
