package com.example.petu.feature.period.ui.history

import com.example.petu.core.designsystem.components.PetuActionButton
import com.example.petu.core.designsystem.components.PetuActionStyle

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.petu.core.designsystem.components.PetuDatePickerDialog
import com.example.petu.core.designsystem.components.PetuListDivider
import com.example.petu.core.designsystem.components.PetuListRow
import com.example.petu.core.designsystem.components.PetuOutlineCard
import com.example.petu.core.designsystem.components.PetuPillButton
import com.example.petu.core.designsystem.components.PetuTopBar
import com.example.petu.core.designsystem.theme.PetuInkMuted
import com.example.petu.feature.period.data.model.CycleEntry
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

@Composable
fun PeriodHistoryScreen(
    onNavigateBack: () -> Unit,
    viewModel: PeriodHistoryViewModel = hiltViewModel(),
) {
    val uiState by viewModel.state.collectAsStateWithLifecycle()
    var editingEntry by remember { mutableStateOf<CycleEntry?>(null) }
    var showNewEntryDialog by remember { mutableStateOf(false) }

    if (showNewEntryDialog || editingEntry != null) {
        CycleEditDialog(
            existing = editingEntry,
            defaultPeriodLengthDays = uiState.defaultPeriodLengthDays,
            onDismiss = {
                showNewEntryDialog = false
                editingEntry = null
            },
            onSave = { startDate, endDate ->
                viewModel.onSaveCycle(editingEntry?.id, startDate, endDate)
                showNewEntryDialog = false
                editingEntry = null
            },
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(horizontal = 18.dp)
                .padding(top = 4.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            PetuTopBar(title = "Cycle history", onNavigateBack = onNavigateBack)

            PetuPillButton(text = "Add past cycle", onClick = { showNewEntryDialog = true })

            if (uiState.entries.isEmpty()) {
                Text(
                    text = "No cycles logged yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = PetuInkMuted,
                    modifier = Modifier.padding(top = 8.dp),
                )
            } else {
                PetuOutlineCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                    val sorted = uiState.entries.sortedByDescending { it.startDate }
                    sorted.forEachIndexed { index, entry ->
                        val end = entry.endDate
                        PetuListRow(
                            title = formatCycleRange(entry.startDate, end),
                            subtitle = end?.let { "${ChronoUnit.DAYS.between(entry.startDate, it) + 1} days" },
                            onClick = { editingEntry = entry },
                            trailing = {
                                IconButton(onClick = { viewModel.onDelete(entry.id) }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Delete cycle", tint = MaterialTheme.colorScheme.error)
                                }
                            },
                        )
                        if (index != sorted.lastIndex) PetuListDivider()
                    }
                }
            }
        }
    }
}

/**
 * Not private - also reused by [com.example.petu.feature.period.ui.home.PeriodHomeScreen]
 * as the single "Log period" entry point. [initialStartDate] prefills a newly logged
 * period from a calendar tap; an existing entry retains its own recorded start date.
 *
 * Takes only a start date as real input - the end date is always derived from it
 * automatically, never asked for separately: [defaultPeriodLengthDays] (the user's own
 * average, from Period Settings/history, falling back to CycleCalculator's default) for a
 * fresh log, or - when editing a cycle that already has a real recorded end date - that
 * cycle's own actual length, so nudging its start date preserves how long it actually
 * lasted instead of silently resetting it to the population average.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CycleEditDialog(
    existing: CycleEntry?,
    defaultPeriodLengthDays: Int,
    onDismiss: () -> Unit,
    onSave: (startDate: LocalDate, endDate: LocalDate?) -> Unit,
    initialStartDate: LocalDate = LocalDate.now(),
) {
    var startDateEpochDay by rememberSaveable(existing?.id, initialStartDate.toEpochDay()) {
        mutableStateOf((existing?.startDate ?: initialStartDate).toEpochDay())
    }
    val startDate = LocalDate.ofEpochDay(startDateEpochDay)
    var showStartPicker by rememberSaveable { mutableStateOf(false) }

    val periodLengthDays = remember(existing, defaultPeriodLengthDays) {
        val existingEnd = existing?.endDate
        if (existing != null && existingEnd != null) {
            (ChronoUnit.DAYS.between(existing.startDate, existingEnd) + 1).toInt()
        } else {
            defaultPeriodLengthDays
        }
    }
    val endDate = startDate.plusDays((periodLengthDays - 1).toLong())

    if (showStartPicker) {
        PetuDatePickerDialog(
            initialDate = startDate,
            onDismiss = { showStartPicker = false },
            onDateSelected = {
                startDateEpochDay = it.toEpochDay()
                showStartPicker = false
            },
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Log period" else "Edit period") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Start date", style = MaterialTheme.typography.labelMedium, color = PetuInkMuted)
                    PetuPillButton(text = formatFullPeriodDate(startDate), onClick = { showStartPicker = true })
                }
                Text(
                    text = "Expected to end ${formatFullPeriodDate(endDate)} ($periodLengthDays day${if (periodLengthDays == 1) "" else "s"})",
                    style = MaterialTheme.typography.bodySmall,
                    color = PetuInkMuted,
                )
            }
        },
        confirmButton = {
            PetuActionButton(onClick = { onSave(startDate, endDate) }, style = PetuActionStyle.Primary) { Text("Save") }
        },
        dismissButton = { PetuActionButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

internal fun formatCycleHistoryDate(date: LocalDate, currentYear: Int = LocalDate.now().year): String =
    date.format(
        DateTimeFormatter.ofPattern(
            if (date.year == currentYear) "d MMM" else "d MMM yyyy",
            Locale.ENGLISH,
        ),
    )

private fun formatCycleRange(start: LocalDate, end: LocalDate?): String =
    "${formatCycleHistoryDate(start)} – ${end?.let(::formatCycleHistoryDate) ?: "ongoing"}"

private fun formatFullPeriodDate(date: LocalDate): String =
    date.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH))
