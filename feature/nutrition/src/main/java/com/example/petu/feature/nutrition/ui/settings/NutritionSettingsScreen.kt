package com.example.petu.feature.nutrition.ui.settings

import androidx.compose.foundation.layout.WindowInsets

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.petu.core.designsystem.components.PetuListDivider
import com.example.petu.core.designsystem.components.PetuListRow
import com.example.petu.core.designsystem.components.PetuOutlineCard
import com.example.petu.core.designsystem.components.PetuTopBar
import com.example.petu.core.designsystem.theme.PetuInkMuted

@Composable
fun NutritionSettingsScreen(
    onNavigateBack: () -> Unit,
    onNavigateToTargets: () -> Unit,
    onNavigateToSavedMeals: () -> Unit,
) {
    Scaffold(containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(horizontal = 18.dp)
                .padding(top = 14.dp, bottom = 16.dp),
        ) {
            PetuTopBar(title = "Nutrition settings", onNavigateBack = onNavigateBack)
            Spacer(modifier = Modifier.height(12.dp))
            NutritionSettingsContent(
                onNavigateToTargets = onNavigateToTargets,
                onNavigateToSavedMeals = onNavigateToSavedMeals,
            )
        }
    }
}

@Composable
fun NutritionSettingsContent(
    onNavigateToTargets: () -> Unit,
    onNavigateToSavedMeals: () -> Unit,
    viewModel: NutritionSettingsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    PetuOutlineCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
    ) {
        PetuListRow(
            title = "Daily Nutrition Targets",
            subtitle = "Set your daily goals for all nutrients",
            onClick = onNavigateToTargets,
            trailing = { RowChevron() },
        )
        PetuListDivider()
        PetuListRow(
            title = "Favourite meals",
            subtitle = "Manage meals you want to reuse quickly",
            onClick = onNavigateToSavedMeals,
            trailing = { RowChevron() },
        )
        PetuListDivider()
        PetuListRow(
            title = "Connect to Fitbit",
            subtitle = "Automatically log your meals to your Fitbit account",
            onClick = { viewModel.connectFitbit(context) },
            trailing = { RowChevron() },
        )
    }
}

@Composable
private fun RowChevron() {
    Text(text = "›", fontSize = 18.sp, color = PetuInkMuted)
}
