package com.example.petu.feature.period.ui.home

import com.example.petu.core.designsystem.components.PetuActionButton

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.petu.core.designsystem.components.PetuOutlinedPillButton
import com.example.petu.core.designsystem.components.PetuPillButton
import com.example.petu.core.designsystem.components.PetuTopBar
import com.example.petu.core.designsystem.theme.PetuInkMuted
import com.example.petu.feature.period.domain.model.CycleCalculator
import com.example.petu.feature.period.domain.model.CycleStats
import com.example.petu.feature.period.ui.history.CycleEditDialog
import com.example.petu.feature.period.ui.history.formatCycleHistoryDate
import com.example.petu.feature.period.ui.period.periodEstimateLabel
import com.example.petu.core.ui.mvi.CollectEffects
import com.example.petu.feature.period.ui.symptom.SymptomLogViewModel
import com.example.petu.feature.period.ui.symptom.SymptomLogEffect
import com.example.petu.feature.period.ui.symptom.SymptomLogEditor
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit

@Composable
fun PeriodHomeScreen(
    onNavigateBack: () -> Unit,
    onNavigateToHistory: () -> Unit,
    onNavigateToSymptomLog: (LocalDate, Boolean) -> Unit,
    onNavigateToSettings: () -> Unit,
    viewModel: PeriodHomeViewModel = hiltViewModel(),
    symptomViewModel: SymptomLogViewModel = hiltViewModel(),
) {
    val uiState by viewModel.state.collectAsStateWithLifecycle()
    val today = uiState.today
    // Store epoch days rather than LocalDate objects so an open dialog survives rotation.
    var selectedDateEpochDay by rememberSaveable { mutableStateOf<Long?>(null) }
    var periodEditorEpochDay by rememberSaveable { mutableStateOf<Long?>(null) }
    var periodEditorEntryId by rememberSaveable { mutableStateOf<Long?>(null) }

    CollectEffects(viewModel) {
        periodEditorEpochDay = null
        periodEditorEntryId = null
    }

    CollectEffects(symptomViewModel) { effect ->
        when (effect) {
            is SymptomLogEffect.Saved -> onNavigateToSymptomLog(effect.date, false)
        }
    }
    SymptomLogEditor(symptomViewModel)

    selectedDateEpochDay?.takeIf { uiState.isLoaded }?.let { epochDay ->
        val date = LocalDate.ofEpochDay(epochDay)
        val existing = periodEntryForDate(uiState.entries, date, today)
        AlertDialog(
            onDismissRequest = { selectedDateEpochDay = null },
            title = { Text(date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG))) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    PetuPillButton(
                        text = if (existing == null) "Log period" else "Edit period",
                        onClick = {
                            selectedDateEpochDay = null
                            viewModel.onCycleEditorOpened()
                            periodEditorEpochDay = epochDay
                            periodEditorEntryId = existing?.id
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = existing != null || !date.isAfter(today),
                    )
                    if (date.isAfter(today)) {
                        Text("Periods and symptoms can be logged for today or earlier.", style = MaterialTheme.typography.bodySmall)
                    }
                    PetuOutlinedPillButton(
                        text = if (date in uiState.loggedSymptomDates) "Edit symptoms" else "Log symptoms",
                        onClick = {
                            selectedDateEpochDay = null
                            symptomViewModel.onOpenEditor(date)
                        },
                        enabled = !date.isAfter(today),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                PetuActionButton(onClick = { selectedDateEpochDay = null }) { Text("Cancel") }
            },
        )
    }

    // Resolve a restored edit against the stored entries before rendering its draft.
    // Otherwise the initial empty state briefly treats it as a new period and resets
    // rememberSaveable dates when the existing row arrives.
    periodEditorEpochDay?.takeIf { uiState.isLoaded }?.let { epochDay ->
        val date = LocalDate.ofEpochDay(epochDay)
        // Retain the chosen row even if a time-zone change moves today before the
        // selected day of an ongoing period. Relative shading must not reset its draft.
        val existing = periodEditorEntryId?.let { id -> uiState.entries.firstOrNull { it.id == id } }
        CycleEditDialog(
            existing = existing,
            initialStartDate = date,
            today = today,
            defaultPeriodLengthDays = uiState.stats.averagePeriodLengthDays ?: CycleCalculator.DEFAULT_PERIOD_LENGTH_DAYS,
            isSaving = uiState.isSavingCycle,
            saveError = uiState.cycleSaveError,
            onDatesChanged = viewModel::onCycleEditorOpened,
            onDismiss = {
                periodEditorEpochDay = null
                periodEditorEntryId = null
            },
            onSave = { startDate, endDate ->
                viewModel.onLogPeriod(existing?.id, startDate, endDate)
            },
        )
    }

    // AppNavHost already applies the shell's safe-area padding. A second Scaffold
    // here would add the status-bar inset again and create the large empty header.
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp)
            .padding(top = 4.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PetuTopBar(
            title = "Period",
            onNavigateBack = onNavigateBack,
            actions = {
                IconButton(onClick = onNavigateToHistory) {
                    Icon(Icons.Filled.History, contentDescription = "Cycle history")
                }
                IconButton(onClick = onNavigateToSettings) {
                    Icon(Icons.Filled.Settings, contentDescription = "Period settings")
                }
            },
        )

        CycleSummary(stats = uiState.stats, today = today)

        MonthCalendar(
            month = uiState.month,
            periodDates = uiState.periodDatesInMonth,
            predictedPeriodDates = uiState.predictedPeriodDatesInMonth,
            ovulationDates = uiState.ovulationDatesInMonth,
            fertileWindowDates = uiState.fertileWindowDatesInMonth,
            symptomDates = uiState.symptomDatesInMonth,
            today = today,
            onPreviousMonth = viewModel::onPreviousMonth,
            onNextMonth = viewModel::onNextMonth,
            onDateClick = { selectedDateEpochDay = it.toEpochDay() },
            modifier = Modifier.fillMaxWidth(),
        )

        Text(
            "Cycle and fertility dates are estimates, not ovulation measurements. Do not use them as contraception. " +
                "Petu is not a medical device; consult a qualified healthcare professional for advice.",
            style = MaterialTheme.typography.bodySmall,
            color = PetuInkMuted,
        )

    }
}

@Composable
private fun CycleSummary(stats: CycleStats, today: LocalDate, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        if (stats.currentDayOfCycle == null) {
            Text(
                text = stats.futureLoggedPeriodStart?.let {
                    "A period is logged for ${formatCycleHistoryDate(it, today.year)}. Edit its start date to continue tracking."
                } ?: "No periods logged yet. Tap a date on the calendar to begin.",
                style = MaterialTheme.typography.bodyMedium,
                color = PetuInkMuted,
            )
        } else {
            Text(
                text = "Day ${stats.currentDayOfCycle} of cycle",
                style = MaterialTheme.typography.headlineMedium,
            )
            stats.nextPeriodEstimate?.let { estimate ->
                Text(
                    text = nextPeriodLabel(estimate, today),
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

private fun nextPeriodLabel(estimate: LocalDate, today: LocalDate): String {
    val daysUntil = ChronoUnit.DAYS.between(today, estimate)
    return periodEstimateLabel(daysUntil)
}
