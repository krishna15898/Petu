package com.example.petu.ui.dashboard

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.petu.core.designsystem.components.AddAppTile
import com.example.petu.core.designsystem.components.AppIconTile
import com.example.petu.core.designsystem.components.SectionLabel
import com.example.petu.core.designsystem.theme.AppTints
import com.example.petu.core.designsystem.theme.InstrumentSerif
import com.example.petu.core.designsystem.theme.PetuBentoBackground
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun DashboardScreen(
    onNavigateToCapture: () -> Unit,
    onNavigateToNutrition: () -> Unit,
    onNavigateToTodo: () -> Unit,
    onNavigateToNotes: () -> Unit,
    onNavigateToPeriod: () -> Unit,
    onNavigateToFinance: () -> Unit,
    onNavigateToInvestments: () -> Unit,
    nutritionDashboardCard: @Composable (onOpenApp: () -> Unit) -> Unit,
    todoDashboardCard: @Composable (onOpenApp: () -> Unit) -> Unit,
    notesDashboardCard: @Composable (onOpenApp: () -> Unit) -> Unit,
    periodDashboardCard: @Composable (onOpenApp: () -> Unit) -> Unit,
    financeDashboardCard: @Composable (onOpenApp: () -> Unit) -> Unit,
    investmentsDashboardCard: @Composable (onOpenApp: () -> Unit) -> Unit,
    viewModel: DashboardViewModel = hiltViewModel(),
) {
    val uiState by viewModel.state.collectAsState()
    DashboardContent(
        uiState = uiState,
        onNavigateToCapture = onNavigateToCapture,
        onNavigateToNutrition = onNavigateToNutrition,
        onNavigateToTodo = onNavigateToTodo,
        onNavigateToNotes = onNavigateToNotes,
        onNavigateToPeriod = onNavigateToPeriod,
        onNavigateToFinance = onNavigateToFinance,
        onNavigateToInvestments = onNavigateToInvestments,
        nutritionDashboardCard = nutritionDashboardCard,
        todoDashboardCard = todoDashboardCard,
        notesDashboardCard = notesDashboardCard,
        periodDashboardCard = periodDashboardCard,
        financeDashboardCard = financeDashboardCard,
        investmentsDashboardCard = investmentsDashboardCard,
    )
}

/** Stateless rendering of the dashboard - also the entry point for Compose previews/screenshots. */
@Composable
fun DashboardContent(
    uiState: DashboardUiState,
    onNavigateToCapture: () -> Unit,
    onNavigateToNutrition: () -> Unit,
    onNavigateToTodo: () -> Unit,
    onNavigateToNotes: () -> Unit,
    onNavigateToPeriod: () -> Unit,
    onNavigateToFinance: () -> Unit,
    onNavigateToInvestments: () -> Unit,
    nutritionDashboardCard: @Composable (onOpenApp: () -> Unit) -> Unit = {},
    todoDashboardCard: @Composable (onOpenApp: () -> Unit) -> Unit = {},
    notesDashboardCard: @Composable (onOpenApp: () -> Unit) -> Unit = {},
    periodDashboardCard: @Composable (onOpenApp: () -> Unit) -> Unit = {},
    financeDashboardCard: @Composable (onOpenApp: () -> Unit) -> Unit = {},
    investmentsDashboardCard: @Composable (onOpenApp: () -> Unit) -> Unit = {},
) {
    Scaffold(
        containerColor = PetuBentoBackground,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(horizontal = 18.dp)
                .padding(top = 14.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            DashboardHeader(dateLabel = uiState.today.format(DASHBOARD_DATE_FORMAT))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    financeDashboardCard(onNavigateToFinance)
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    nutritionDashboardCard(onNavigateToNutrition)
                    todoDashboardCard(onNavigateToTodo)
                }
            }

            notesDashboardCard(onNavigateToNotes)

            periodDashboardCard(onNavigateToPeriod)

            investmentsDashboardCard(onNavigateToInvestments)

            AppsRow(
                onNavigateToNutrition = onNavigateToNutrition,
                onNavigateToTodo = onNavigateToTodo,
                onNavigateToNotes = onNavigateToNotes,
                onNavigateToPeriod = onNavigateToPeriod,
                onNavigateToFinance = onNavigateToFinance,
                onNavigateToInvestments = onNavigateToInvestments,
            )
        }
    }
}

private val DASHBOARD_DATE_FORMAT: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEE '·' MMM d", Locale.getDefault())

@Composable
private fun DashboardHeader(dateLabel: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "petu",
            fontFamily = InstrumentSerif,
            fontStyle = FontStyle.Italic,
            style = MaterialTheme.typography.headlineMedium,
        )
        SectionLabel(text = dateLabel)
    }
}

@Composable
private fun AppsRow(
    onNavigateToNutrition: () -> Unit,
    onNavigateToTodo: () -> Unit,
    onNavigateToNotes: () -> Unit,
    onNavigateToPeriod: () -> Unit,
    onNavigateToFinance: () -> Unit,
    onNavigateToInvestments: () -> Unit,
) {
    Column {
        SectionLabel(text = "Apps", modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AppIconTile(
                label = "Nutrition",
                glyph = "N",
                containerColor = AppTints.Nutrition.container,
                onContainerColor = AppTints.Nutrition.onContainer,
                onClick = onNavigateToNutrition,
            )
            AppIconTile(
                label = "Spends",
                glyph = "S",
                containerColor = AppTints.Finance.container,
                onContainerColor = AppTints.Finance.onContainer,
                onClick = onNavigateToFinance,
            )
            AppIconTile(
                label = "Todo",
                glyph = "T",
                containerColor = AppTints.Todo.container,
                onContainerColor = AppTints.Todo.onContainer,
                onClick = onNavigateToTodo,
            )
            AppIconTile(
                label = "Notes",
                glyph = "No",
                containerColor = AppTints.Notes.container,
                onContainerColor = AppTints.Notes.onContainer,
                onClick = onNavigateToNotes,
            )
            AppIconTile(
                label = "Period",
                glyph = "P",
                containerColor = AppTints.Period.container,
                onContainerColor = AppTints.Period.onContainer,
                onClick = onNavigateToPeriod,
            )
            AppIconTile(
                label = "Net Worth",
                glyph = "NW",
                containerColor = AppTints.Investments.container,
                onContainerColor = AppTints.Investments.onContainer,
                onClick = onNavigateToInvestments,
            )
            AddAppTile()
        }
    }
}
