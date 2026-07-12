package com.example.petu.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.petu.core.designsystem.components.AddAppTile
import com.example.petu.core.designsystem.components.AppIconTile
import com.example.petu.core.designsystem.components.MiniAppSummaryCard
import com.example.petu.core.designsystem.components.PetuBottomNavBar
import com.example.petu.core.designsystem.components.PetuNavTab
import com.example.petu.core.designsystem.components.PetuPillButton
import com.example.petu.core.designsystem.components.SectionLabel
import com.example.petu.core.designsystem.theme.AppTints
import com.example.petu.core.designsystem.theme.InstrumentSerif
import com.example.petu.core.designsystem.theme.PetuInk
import com.example.petu.core.designsystem.theme.PetuLavenderContainer
import com.example.petu.core.designsystem.theme.PetuLavenderDeep
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun DashboardScreen(
    onNavigateToCapture: () -> Unit,
    onNavigateToNutrition: () -> Unit,
    onNavigateToApps: () -> Unit,
    onNavigateToSettings: () -> Unit,
    viewModel: DashboardViewModel = hiltViewModel(),
) {
    val uiState by viewModel.state.collectAsState()
    DashboardContent(
        uiState = uiState,
        onNavigateToCapture = onNavigateToCapture,
        onNavigateToNutrition = onNavigateToNutrition,
        onNavigateToApps = onNavigateToApps,
        onNavigateToSettings = onNavigateToSettings,
    )
}

/** Stateless rendering of the dashboard - also the entry point for Compose previews/screenshots. */
@Composable
fun DashboardContent(
    uiState: DashboardUiState,
    onNavigateToCapture: () -> Unit,
    onNavigateToNutrition: () -> Unit,
    onNavigateToApps: () -> Unit,
    onNavigateToSettings: () -> Unit,
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 20.dp)
                .padding(top = 14.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(13.dp),
        ) {
            DashboardHeader(dateLabel = uiState.today.format(DASHBOARD_DATE_FORMAT))

            NutritionCard(
                summary = uiState.nutrition,
                onLogMeal = onNavigateToCapture,
            )
            FinanceCardPlaceholder()
            TodoCardPlaceholder()
            NotesCardPlaceholder()

            AppsRow(onNavigateToNutrition = onNavigateToNutrition)

            Box(modifier = Modifier.weight(1f))

            PetuBottomNavBar(
                selected = PetuNavTab.Home,
                onSelect = { tab ->
                    when (tab) {
                        PetuNavTab.Home -> Unit
                        PetuNavTab.Apps -> onNavigateToApps()
                        PetuNavTab.Settings -> onNavigateToSettings()
                    }
                },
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
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "petu",
            fontFamily = InstrumentSerif,
            fontStyle = FontStyle.Italic,
            style = MaterialTheme.typography.headlineMedium,
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionLabel(text = dateLabel)
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(PetuLavenderContainer, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "K",
                    color = PetuLavenderDeep,
                    fontFamily = InstrumentSerif,
                    style = MaterialTheme.typography.titleLarge,
                )
            }
        }
    }
}

@Composable
private fun NutritionCard(summary: NutritionSummary, onLogMeal: () -> Unit) {
    MiniAppSummaryCard(tint = AppTints.Nutrition, modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            SectionLabel(text = "Nutrition", color = AppTints.Nutrition.onContainer)
            Text(
                text = "${summary.percentOfTarget}% of target",
                style = MaterialTheme.typography.labelSmall,
                color = AppTints.Nutrition.onContainer,
            )
        }
        Row(
            modifier = Modifier.padding(top = 10.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "${summary.consumedKcal}",
                fontFamily = InstrumentSerif,
                style = MaterialTheme.typography.headlineLarge,
                color = PetuInk,
            )
            Text(
                text = "of ${summary.targetKcal} kcal",
                style = MaterialTheme.typography.bodyMedium,
                color = AppTints.Nutrition.onContainer,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 12.dp)
                .height(6.dp)
                .background(AppTints.Nutrition.onContainer.copy(alpha = 0.16f), RoundedCornerShape(3.dp)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(summary.percentOfTarget / 100f)
                    .height(6.dp)
                    .background(AppTints.Nutrition.accent, RoundedCornerShape(3.dp)),
            )
        }
        PetuPillButton(text = "Log a meal", onClick = onLogMeal, modifier = Modifier.padding(top = 14.dp))
    }
}

@Composable
private fun FinanceCardPlaceholder() {
    MiniAppSummaryCard(tint = AppTints.Finance, modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            SectionLabel(text = "Finance", color = AppTints.Finance.onContainer)
            Text(
                text = "3 to review",
                style = MaterialTheme.typography.labelSmall,
                color = AppTints.Finance.onContainer,
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.background, RoundedCornerShape(100))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
        Column(modifier = Modifier.padding(top = 10.dp)) {
            Text(
                text = "₹18,240",
                fontFamily = InstrumentSerif,
                style = MaterialTheme.typography.headlineLarge,
                color = PetuInk,
            )
            Text(
                text = "spent in July",
                style = MaterialTheme.typography.bodySmall,
                color = AppTints.Finance.onContainer,
            )
        }
    }
}

@Composable
private fun TodoCardPlaceholder() {
    MiniAppSummaryCard(tint = AppTints.Todo, modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            SectionLabel(text = "Todo", color = AppTints.Todo.onContainer)
            Text(
                text = "3 due today · 1 overdue",
                style = MaterialTheme.typography.labelSmall,
                color = AppTints.Todo.onContainer,
            )
        }
        Column(modifier = Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            TodoRow(text = "Pay electricity bill", done = true)
            TodoRow(text = "Renew mutual fund SIP", done = false)
            TodoRow(text = "Call landlord about lease", done = false)
        }
    }
}

@Composable
private fun TodoRow(text: String, done: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            modifier = Modifier
                .size(16.dp)
                .border(1.5.dp, AppTints.Todo.accent, CircleShape)
                .let { if (done) it.background(AppTints.Todo.accent, CircleShape) else it },
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (done) AppTints.Todo.onContainer.copy(alpha = 0.5f) else PetuInk,
            textDecoration = if (done) TextDecoration.LineThrough else null,
        )
    }
}

@Composable
private fun NotesCardPlaceholder() {
    MiniAppSummaryCard(tint = AppTints.Notes, modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            SectionLabel(text = "Notes", color = AppTints.Notes.onContainer)
            Text(text = "Pinned", style = MaterialTheme.typography.labelSmall, color = AppTints.Notes.onContainer)
        }
        Text(
            text = "Apartment checklist",
            fontFamily = InstrumentSerif,
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.padding(top = 8.dp),
        )
        Text(
            text = "Water filter service, balcony plants, fix door latch…",
            style = MaterialTheme.typography.bodySmall,
            color = AppTints.Notes.accent,
            modifier = Modifier.padding(top = 3.dp),
        )
    }
}

@Composable
private fun AppsRow(onNavigateToNutrition: () -> Unit) {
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
                label = "Finance",
                glyph = "F",
                containerColor = AppTints.Finance.container,
                onContainerColor = AppTints.Finance.onContainer,
            )
            AppIconTile(
                label = "Todo",
                glyph = "T",
                containerColor = AppTints.Todo.container,
                onContainerColor = AppTints.Todo.onContainer,
            )
            AppIconTile(
                label = "Notes",
                glyph = "No",
                containerColor = AppTints.Notes.container,
                onContainerColor = AppTints.Notes.onContainer,
            )
            AddAppTile()
        }
    }
}
