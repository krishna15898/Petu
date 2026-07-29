package com.example.petu.feature.period.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.petu.core.designsystem.components.PetuPillButton
import com.example.petu.core.designsystem.components.PetuTopBar
import com.example.petu.core.designsystem.theme.InstrumentSerif
import com.example.petu.core.designsystem.theme.PetuInkMuted
import com.example.petu.feature.period.domain.model.CycleCalculator
import com.example.petu.feature.period.domain.model.CycleStats
import com.example.petu.feature.period.ui.history.CycleEditDialog
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

@Composable
fun PeriodHomeScreen(
    onNavigateBack: () -> Unit,
    onNavigateToHistory: () -> Unit,
    onNavigateToSymptomLog: () -> Unit,
    onNavigateToSettings: () -> Unit,
    viewModel: PeriodHomeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.state.collectAsState()
    var showLogPeriodDialog by remember { mutableStateOf(false) }

    if (showLogPeriodDialog) {
        CycleEditDialog(
            existing = uiState.openCycle,
            defaultPeriodLengthDays = uiState.stats.averagePeriodLengthDays ?: CycleCalculator.DEFAULT_PERIOD_LENGTH_DAYS,
            onDismiss = { showLogPeriodDialog = false },
            onSave = { startDate, endDate ->
                viewModel.onLogPeriod(uiState.openCycle?.id, startDate, endDate)
                showLogPeriodDialog = false
            },
        )
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(horizontal = 18.dp)
                .padding(top = 14.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            PetuTopBar(
                title = "Period",
                onNavigateBack = onNavigateBack,
                actions = {
                    IconButton(onClick = onNavigateToSymptomLog) {
                        Icon(Icons.Filled.EditNote, contentDescription = "Log symptoms")
                    }
                    IconButton(onClick = onNavigateToHistory) {
                        Icon(Icons.Filled.History, contentDescription = "Cycle history")
                    }
                    IconButton(onClick = onNavigateToSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = "Period settings")
                    }
                },
            )

            CycleSummary(stats = uiState.stats)

            MonthCalendar(
                month = uiState.month,
                periodDates = uiState.periodDatesInMonth,
                predictedPeriodDates = uiState.predictedPeriodDatesInMonth,
                ovulationDates = uiState.ovulationDatesInMonth,
                fertileWindowDates = uiState.fertileWindowDatesInMonth,
                symptomDates = uiState.symptomDatesInMonth,
                today = LocalDate.now(),
                onPreviousMonth = viewModel::onPreviousMonth,
                onNextMonth = viewModel::onNextMonth,
                modifier = Modifier.fillMaxWidth(),
            )

            PetuPillButton(text = "Log period", onClick = { showLogPeriodDialog = true })
        }
    }
}

@Composable
private fun CycleSummary(stats: CycleStats, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        if (stats.currentDayOfCycle == null) {
            Text(
                text = "No cycles logged yet. Log your period start to begin tracking.",
                style = MaterialTheme.typography.bodyMedium,
                color = PetuInkMuted,
            )
        } else {
            Text(
                text = "Day ${stats.currentDayOfCycle} of cycle",
                fontFamily = InstrumentSerif,
                style = MaterialTheme.typography.headlineMedium,
            )
            stats.nextPeriodEstimate?.let { estimate ->
                Text(
                    text = nextPeriodLabel(estimate),
                    style = MaterialTheme.typography.bodyMedium,
                    color = PetuInkMuted,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            if (stats.fertileWindowStart != null && stats.fertileWindowEnd != null) {
                Text(
                    text = fertileWindowLabel(stats.fertileWindowStart, stats.fertileWindowEnd),
                    style = MaterialTheme.typography.bodyMedium,
                    color = PetuInkMuted,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}

private val FERTILE_WINDOW_DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d")

private fun fertileWindowLabel(start: LocalDate, end: LocalDate): String =
    "Estimated fertile window: ${FERTILE_WINDOW_DATE_FORMAT.format(start)} – ${FERTILE_WINDOW_DATE_FORMAT.format(end)}"

private fun nextPeriodLabel(estimate: LocalDate): String {
    val daysUntil = ChronoUnit.DAYS.between(LocalDate.now(), estimate)
    return when {
        daysUntil > 0 -> "Period expected in $daysUntil day${if (daysUntil == 1L) "" else "s"}"
        daysUntil == 0L -> "Period expected today"
        else -> "Period expected ${-daysUntil} day${if (daysUntil == -1L) "" else "s"} ago"
    }
}
