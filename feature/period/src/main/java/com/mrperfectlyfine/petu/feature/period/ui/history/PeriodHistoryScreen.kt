package com.mrperfectlyfine.petu.feature.period.ui.history

import com.mrperfectlyfine.petu.core.designsystem.components.PetuActionButton
import com.mrperfectlyfine.petu.core.designsystem.components.PetuActionStyle

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.mrperfectlyfine.petu.core.designsystem.components.PetuDatePickerDialog
import com.mrperfectlyfine.petu.core.designsystem.components.PetuListDivider
import com.mrperfectlyfine.petu.core.designsystem.components.PetuListRow
import com.mrperfectlyfine.petu.core.designsystem.components.PetuOutlineCard
import com.mrperfectlyfine.petu.core.designsystem.components.PetuPillButton
import com.mrperfectlyfine.petu.core.designsystem.components.PetuTopBar
import com.mrperfectlyfine.petu.core.designsystem.theme.PetuInkMuted
import com.mrperfectlyfine.petu.feature.period.data.model.CycleEntry
import com.mrperfectlyfine.petu.core.ui.mvi.CollectEffects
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
    var editingEntryId by rememberSaveable { mutableStateOf<Long?>(null) }
    val editingEntry = uiState.entries.firstOrNull { it.id == editingEntryId }

    CollectEffects(viewModel) {
        editingEntryId = null
    }

    if (editingEntry != null) {
        CycleEditDialog(
            existing = editingEntry,
            initialStartDate = editingEntry.startDate,
            today = uiState.today,
            defaultPeriodLengthDays = uiState.defaultPeriodLengthDays,
            isSaving = uiState.isSavingCycle,
            saveError = uiState.cycleSaveError,
            onDatesChanged = viewModel::onCycleEditorOpened,
            onDismiss = {
                editingEntryId = null
            },
            onSave = { startDate, endDate ->
                viewModel.onSaveCycle(editingEntry.id, startDate, endDate)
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
            uiState.deleteError?.let { Text(it, color = MaterialTheme.colorScheme.error) }

            if (uiState.entries.isEmpty()) {
                Text(
                    text = "No periods logged yet. Tap a date on the Period calendar to add one.",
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
                            title = formatCycleRange(entry.startDate, end, uiState.today.year),
                            subtitle = end?.let {
                                val days = ChronoUnit.DAYS.between(entry.startDate, it) + 1
                                "$days day${if (days == 1L) "" else "s"}"
                            },
                            onClick = {
                                viewModel.onCycleEditorOpened()
                                editingEntryId = entry.id
                            },
                            trailing = {
                                IconButton(onClick = { viewModel.onDelete(entry.id) }, enabled = entry.id !in uiState.deletingCycleIds) {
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
 * Not private - also reused by [com.mrperfectlyfine.petu.feature.period.ui.home.PeriodHomeScreen]
 * for the calendar's "Log period" action. [initialStartDate] prefills a newly logged
 * period from a calendar tap; an existing entry retains its own recorded start date.
 *
 * A new log starts with the configured/history period length. Both endpoints remain
 * editable drafts until Save. Moving the start preserves the current draft duration,
 * including a manually adjusted end; existing ongoing entries retain a null end until
 * the user explicitly sets one. Ongoing state is also a saveable draft.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CycleEditDialog(
    existing: CycleEntry?,
    defaultPeriodLengthDays: Int,
    onDismiss: () -> Unit,
    onSave: (startDate: LocalDate, endDate: LocalDate?) -> Unit,
    today: LocalDate,
    initialStartDate: LocalDate = existing?.startDate ?: today,
    isSaving: Boolean = false,
    saveError: String? = null,
    onDatesChanged: () -> Unit = {},
) {
    var startDateEpochDay by rememberSaveable(existing?.id, initialStartDate.toEpochDay()) {
        mutableStateOf((existing?.startDate ?: initialStartDate).toEpochDay())
    }
    val startDate = LocalDate.ofEpochDay(startDateEpochDay)
    var showStartPicker by rememberSaveable { mutableStateOf(false) }
    var showEndPicker by rememberSaveable { mutableStateOf(false) }

    var endDateEpochDay by rememberSaveable(existing?.id, initialStartDate.toEpochDay()) {
        val recordedEnd = existing?.endDate?.takeIf { !it.isBefore(startDate) }
        mutableStateOf((recordedEnd ?: startDate.plusDays(defaultPeriodLengthDays.coerceAtLeast(1).toLong() - 1)).toEpochDay())
    }
    val endDate = LocalDate.ofEpochDay(endDateEpochDay)
    var isOngoing by rememberSaveable(existing?.id, initialStartDate.toEpochDay()) {
        mutableStateOf(existing != null && existing.endDate == null)
    }
    val periodLengthDays = ChronoUnit.DAYS.between(startDate, endDate) + 1
    val dateError = if (startDate.isAfter(today)) "Choose today or an earlier start date." else null

    if (showStartPicker) {
        PetuDatePickerDialog(
            initialDate = startDate,
            maxDate = today,
            onDismiss = { showStartPicker = false },
            onDateSelected = {
                // Preserve the current draft duration, including a manually edited end.
                endDateEpochDay = it.plusDays(periodLengthDays - 1).toEpochDay()
                startDateEpochDay = it.toEpochDay()
                showStartPicker = false
                onDatesChanged()
            },
        )
    }

    if (showEndPicker) {
        PetuDatePickerDialog(
            initialDate = endDate,
            minDate = startDate,
            onDismiss = { showEndPicker = false },
            onDateSelected = {
                endDateEpochDay = it.toEpochDay()
                isOngoing = false
                showEndPicker = false
                onDatesChanged()
            },
        )
    }

    AlertDialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        title = { Text(if (existing == null) "Log period" else "Edit period") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Start date", style = MaterialTheme.typography.labelMedium, color = PetuInkMuted)
                    PetuPillButton(text = formatFullPeriodDate(startDate), onClick = { showStartPicker = true }, enabled = !isSaving)
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("End date", style = MaterialTheme.typography.labelMedium, color = PetuInkMuted)
                    PetuPillButton(text = if (isOngoing) "Set end date" else formatFullPeriodDate(endDate), onClick = { showEndPicker = true }, enabled = !isSaving)
                }
                Row(
                    modifier = Modifier.fillMaxWidth().toggleable(
                        value = isOngoing,
                        enabled = !isSaving,
                        role = Role.Checkbox,
                        onValueChange = {
                            isOngoing = it
                            onDatesChanged()
                        },
                    ),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = isOngoing,
                        enabled = !isSaving,
                        onCheckedChange = null,
                    )
                    Text("Period is ongoing")
                }
                Text(
                    text = if (isOngoing) "No end date saved yet." else "$periodLengthDays day${if (periodLengthDays == 1L) "" else "s"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = PetuInkMuted,
                )
                (dateError ?: saveError)?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            PetuActionButton(onClick = { onSave(startDate, endDate.takeUnless { isOngoing }) }, enabled = !isSaving && dateError == null, style = PetuActionStyle.Primary) { Text(if (isSaving) "Saving…" else "Save") }
        },
        dismissButton = { PetuActionButton(onClick = onDismiss, enabled = !isSaving) { Text("Cancel") } },
    )
}

internal fun formatCycleHistoryDate(date: LocalDate, currentYear: Int = LocalDate.now().year): String =
    date.format(
        DateTimeFormatter.ofPattern(
            if (date.year == currentYear) "d MMM" else "d MMM yyyy",
            Locale.ENGLISH,
        ),
    )

private fun formatCycleRange(start: LocalDate, end: LocalDate?, currentYear: Int): String =
    "${formatCycleHistoryDate(start, currentYear)} – ${end?.let { formatCycleHistoryDate(it, currentYear) } ?: "ongoing"}"

internal fun formatFullPeriodDate(date: LocalDate): String =
    date.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH))
