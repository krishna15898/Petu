package com.example.petu.ui.dashboard

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.petu.core.designsystem.components.AddAppTile
import com.example.petu.core.designsystem.components.AppIconTile
import com.example.petu.core.designsystem.components.PetuBottomNavBar
import com.example.petu.core.designsystem.components.PetuNavTab
import com.example.petu.core.designsystem.components.PetuOutlineCard
import com.example.petu.core.designsystem.components.SectionLabel
import com.example.petu.core.designsystem.theme.AppTints
import com.example.petu.core.designsystem.theme.InstrumentSerif
import com.example.petu.core.designsystem.theme.PetuBarTrack
import com.example.petu.core.designsystem.theme.PetuBentoBackground
import com.example.petu.core.designsystem.theme.PetuInkMuted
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
        containerColor = PetuBentoBackground,
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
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
                FinanceBentoCard(modifier = Modifier.weight(1f).fillMaxHeight())
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    NutritionBentoCard(summary = uiState.nutrition)
                    TodoBentoCard()
                }
            }

            NotesBentoCard()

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

/** Small colored dot used ahead of a bento card's category label. */
@Composable
private fun CategoryDot(color: Color, modifier: Modifier = Modifier) {
    Box(modifier = modifier.size(9.dp).background(color, CircleShape))
}

@Composable
private fun BentoCardLabel(text: String, dotColor: Color) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        CategoryDot(color = dotColor)
        SectionLabel(text = text)
    }
}

@Composable
private fun FinanceBentoCard(modifier: Modifier = Modifier) {
    PetuOutlineCard(modifier = modifier) {
        BentoCardLabel(text = "Finance", dotColor = AppTints.Finance.accent)

        Text(
            text = "Net worth",
            style = MaterialTheme.typography.labelSmall,
            color = PetuInkMuted,
            modifier = Modifier.padding(top = 14.dp),
        )
        Text(
            text = "₹4.28L",
            fontFamily = InstrumentSerif,
            style = MaterialTheme.typography.headlineMedium,
        )
        Text(
            text = "+₹8,120 this month",
            style = MaterialTheme.typography.labelSmall,
            color = AppTints.Finance.onContainer,
            modifier = Modifier
                .padding(top = 6.dp)
                .background(AppTints.Finance.container, RoundedCornerShape(100))
                .padding(horizontal = 9.dp, vertical = 3.dp),
        )

        Text(
            text = "July spend",
            style = MaterialTheme.typography.labelSmall,
            color = PetuInkMuted,
            modifier = Modifier.padding(top = 16.dp),
        )
        Text(
            text = "₹18,240",
            fontFamily = InstrumentSerif,
            style = MaterialTheme.typography.headlineSmall,
        )

        Box(modifier = Modifier.weight(1f))

        FinanceSpendChart(modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
    }
}

@Composable
private fun FinanceSpendChart(modifier: Modifier = Modifier) {
    val barHeights = listOf(12.dp, 22.dp, 16.dp, 26.dp, 34.dp)
    val barColors = listOf(PetuBarTrack, PetuBarTrack, PetuBarTrack, AppTints.Finance.container, AppTints.Finance.accent)
    Row(
        modifier = modifier.height(34.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        barHeights.zip(barColors).forEach { (barHeight, color) ->
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(barHeight)
                    .background(color, RoundedCornerShape(3.dp)),
            )
        }
    }
}

@Composable
private fun NutritionBentoCard(summary: NutritionSummary, modifier: Modifier = Modifier) {
    PetuOutlineCard(modifier = modifier.fillMaxWidth()) {
        BentoCardLabel(text = "Nutrition", dotColor = AppTints.Nutrition.accent)
        Row(
            modifier = Modifier.padding(top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            NutritionRing(
                percent = summary.percentOfTarget,
                trackColor = AppTints.Nutrition.container,
                progressColor = AppTints.Nutrition.accent,
            )
            Column {
                Text(
                    text = "${summary.consumedKcal}",
                    fontFamily = InstrumentSerif,
                    style = MaterialTheme.typography.headlineSmall,
                )
                Text(
                    text = "of ${summary.targetKcal} kcal",
                    style = MaterialTheme.typography.labelSmall,
                    color = PetuInkMuted,
                )
            }
        }
    }
}

@Composable
private fun NutritionRing(
    percent: Int,
    trackColor: Color,
    progressColor: Color,
    modifier: Modifier = Modifier,
) {
    val size = 64.dp
    val strokeWidth = 7.dp
    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.size(size)) {
            val strokeWidthPx = strokeWidth.toPx()
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round),
            )
            drawArc(
                color = progressColor,
                startAngle = -90f,
                sweepAngle = 360f * (percent.coerceIn(0, 100) / 100f),
                useCenter = false,
                style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round),
            )
        }
        Text(text = "$percent%", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun TodoBentoCard(modifier: Modifier = Modifier) {
    PetuOutlineCard(modifier = modifier.fillMaxWidth()) {
        BentoCardLabel(text = "Todo", dotColor = AppTints.Todo.accent)
        Row(
            modifier = Modifier.padding(top = 12.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(text = "3", fontFamily = InstrumentSerif, style = MaterialTheme.typography.headlineMedium)
            Text(text = "due today", style = MaterialTheme.typography.labelSmall, color = PetuInkMuted)
        }
        Text(
            text = "1 overdue",
            style = MaterialTheme.typography.labelSmall,
            color = AppTints.Todo.onContainer,
            modifier = Modifier
                .padding(top = 8.dp)
                .background(AppTints.Todo.container, RoundedCornerShape(100))
                .padding(horizontal = 9.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun NotesBentoCard(modifier: Modifier = Modifier) {
    PetuOutlineCard(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .background(AppTints.Notes.container, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text(text = "A", fontFamily = InstrumentSerif, color = AppTints.Notes.onContainer, fontSize = 17.sp)
            }
            Column {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(text = "Apartment checklist", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Pinned",
                        style = MaterialTheme.typography.labelSmall,
                        color = AppTints.Notes.onContainer,
                        modifier = Modifier
                            .background(AppTints.Notes.container, RoundedCornerShape(100))
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
                Text(
                    text = "Water filter service, balcony plants, fix door latch…",
                    style = MaterialTheme.typography.bodySmall,
                    color = PetuInkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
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
