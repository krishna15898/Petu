package com.mrperfectlyfine.petu.feature.period.ui.home

import com.mrperfectlyfine.petu.core.designsystem.components.PetuActionButton

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.LaunchedEffect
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
import com.mrperfectlyfine.petu.core.designsystem.components.PetuOutlinedPillButton
import com.mrperfectlyfine.petu.core.designsystem.components.PetuPillButton
import com.mrperfectlyfine.petu.core.designsystem.components.PetuTopBar
import com.mrperfectlyfine.petu.core.designsystem.theme.PetuInkMuted
import com.mrperfectlyfine.petu.feature.period.domain.model.CycleCalculator
import com.mrperfectlyfine.petu.feature.period.domain.model.CycleStats
import com.mrperfectlyfine.petu.feature.period.ui.history.CycleEditDialog
import com.mrperfectlyfine.petu.feature.period.ui.history.formatCycleHistoryDate
import com.mrperfectlyfine.petu.feature.period.ui.period.periodEstimateLabel
import com.mrperfectlyfine.petu.core.ui.mvi.CollectEffects
import com.mrperfectlyfine.petu.feature.period.ui.symptom.SymptomLogViewModel
import com.mrperfectlyfine.petu.feature.period.ui.symptom.SymptomLogEffect
import com.mrperfectlyfine.petu.feature.period.ui.symptom.SymptomLogEditor
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit

@OptIn(ExperimentalLayoutApi::class)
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
    var selectedPartner by rememberSaveable { mutableStateOf(false) }
    var selectedPartnerLink by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(uiState.isLoaded, uiState.showPartner, uiState.partnerLinkId) {
        if (uiState.isLoaded && (selectedPartner != uiState.showPartner ||
                (selectedPartner && selectedPartnerLink != uiState.partnerLinkId))) selectedDateEpochDay = null
    }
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

    selectedDateEpochDay?.takeIf { uiState.isLoaded && selectedPartner == uiState.showPartner && (!selectedPartner || selectedPartnerLink == uiState.partnerLinkId) }?.let { epochDay ->
        val date = LocalDate.ofEpochDay(epochDay)
        val existing = periodEntryForDate(uiState.entries, date, today)
        AlertDialog(
            onDismissRequest = { selectedDateEpochDay = null },
            title = { Text(date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG))) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (uiState.showPartner) {
                        periodEntryForDate(uiState.partnerEntries, date, today)?.let { entry ->
                            Text("Period: ${formatCycleHistoryDate(entry.startDate, today.year)} – ${entry.endDate?.let { formatCycleHistoryDate(it, today.year) } ?: "end not logged"}")
                        }
                        uiState.partnerSymptoms[date]?.let { Text(it) }
                        if (date in uiState.predictedPeriodDatesInMonth) Text("Estimated period")
                        if (date in uiState.ovulationDatesInMonth) Text("Estimated ovulation")
                        if (date in uiState.fertileWindowDatesInMonth) Text("Estimated fertile window")
                        Text(if (uiState.partnerSharing) "Shared by ${uiState.partnerName}. Only your partner can edit these records." else "Your partner has sharing turned off.", style = MaterialTheme.typography.bodySmall)
                    } else {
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
                }
            },
            confirmButton = {
                PetuActionButton(onClick = { selectedDateEpochDay = null }) { Text(if (uiState.showPartner) "Close" else "Cancel") }
            },
        )
    }

    // Resolve a restored edit against the stored entries before rendering its draft.
    // Otherwise the initial empty state briefly treats it as a new period and resets
    // rememberSaveable dates when the existing row arrives.
    periodEditorEpochDay?.takeIf { uiState.isLoaded && !uiState.showPartner }?.let { epochDay ->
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
                IconButton(onClick = onNavigateToHistory, enabled = !uiState.showPartner) {
                    Icon(Icons.Filled.History, contentDescription = "Cycle history")
                }
                IconButton(onClick = onNavigateToSettings) {
                    Icon(Icons.Filled.Settings, contentDescription = "Period settings")
                }
            },
        )

        if (uiState.partnerCalendarAvailable) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (uiState.showPartner) PetuOutlinedPillButton("My calendar", onClick = { viewModel.showPartnerCalendar(false) })
            else PetuPillButton("My calendar", onClick = { viewModel.showPartnerCalendar(false) })
            if (uiState.showPartner) PetuPillButton("Partner's calendar", onClick = { viewModel.showPartnerCalendar(true) })
            else PetuOutlinedPillButton("Partner's calendar", onClick = { viewModel.showPartnerCalendar(true) }, enabled = uiState.partnerName != null)
        }
        if (uiState.showPartner) {
            Text("${uiState.partnerName}'s calendar · read only", style = MaterialTheme.typography.titleMedium)
            Text(if (!uiState.partnerSharing) "Your partner has sharing turned off."
                else "Estimates use your partner's shared history. Their personal length settings are not shared.", style = MaterialTheme.typography.bodySmall, color = PetuInkMuted)
        }
        if (uiState.showPartner && uiState.partnerEntries.isEmpty()) Text("No shared period dates yet.", color = PetuInkMuted)
        else CycleSummary(stats = uiState.stats, today = today, readOnly = uiState.showPartner)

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
            onDateClick = { selectedPartner = uiState.showPartner; selectedPartnerLink = uiState.partnerLinkId; selectedDateEpochDay = it.toEpochDay() },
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
private fun CycleSummary(stats: CycleStats, today: LocalDate, modifier: Modifier = Modifier, readOnly: Boolean = false) {
    Column(modifier = modifier) {
        if (stats.currentDayOfCycle == null) {
            Text(
                text = stats.futureLoggedPeriodStart?.let {
                    "A period is logged for ${formatCycleHistoryDate(it, today.year)}. " +
                        if (readOnly) "Your partner can review its start date." else "Edit its start date to continue tracking."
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
