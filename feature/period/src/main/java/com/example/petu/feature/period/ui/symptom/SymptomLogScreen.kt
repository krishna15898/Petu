package com.example.petu.feature.period.ui.symptom

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.petu.core.designsystem.components.PetuDatePickerDialog
import com.example.petu.core.designsystem.components.PetuListDivider
import com.example.petu.core.designsystem.components.PetuListRow
import com.example.petu.core.designsystem.components.PetuOutlineCard
import com.example.petu.core.designsystem.components.PetuOutlinedPillButton
import com.example.petu.core.designsystem.components.PetuPillButton
import com.example.petu.core.designsystem.components.PetuTopBar
import com.example.petu.core.designsystem.components.SectionLabel
import com.example.petu.core.designsystem.theme.PetuInkMuted
import com.example.petu.feature.period.data.model.SymptomLog
import com.example.petu.feature.period.data.model.SymptomTag
import com.example.petu.feature.period.ui.history.formatCycleHistoryDate
import com.example.petu.feature.period.ui.history.formatFullPeriodDate
import java.time.LocalDate

@Composable
fun SymptomLogScreen(
    onNavigateBack: () -> Unit,
    viewModel: SymptomLogViewModel = hiltViewModel(),
) {
    val uiState by viewModel.state.collectAsStateWithLifecycle()
    val localDay by viewModel.localDay.collectAsStateWithLifecycle()
    var showDatePicker by remember { mutableStateOf(false) }

    if (uiState.editorOpen) {
        SymptomLogDialog(
            state = uiState,
            onDismiss = viewModel::onEditorDismissed,
            onDateClick = { showDatePicker = true },
            onTagToggled = viewModel::onTagToggled,
            onNoteChanged = viewModel::onNoteChanged,
            onSave = viewModel::onSave,
        )
    }

    if (showDatePicker && uiState.editorOpen) {
        PetuDatePickerDialog(
            initialDate = uiState.date,
            maxDate = localDay.date,
            onDismiss = { showDatePicker = false },
            onDateSelected = { date ->
                showDatePicker = false
                viewModel.onDateSelected(date)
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
            PetuTopBar(title = "Symptom log", onNavigateBack = onNavigateBack)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel(text = "History")
                uiState.historyDeleteError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                SymptomHistoryList(
                    history = uiState.history,
                    currentYear = localDay.date.year,
                    deletingDates = uiState.deletingDates,
                    onDayClick = viewModel::onOpenEditor,
                    onDayDeleted = viewModel::onHistoryDayDeleted,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SymptomLogDialog(
    state: SymptomLogUiState,
    onDismiss: () -> Unit,
    onDateClick: () -> Unit,
    onTagToggled: (SymptomTag) -> Unit,
    onNoteChanged: (String) -> Unit,
    onSave: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Symptoms") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                PetuPillButton(text = formatFullPeriodDate(state.date), onClick = onDateClick, enabled = !state.isSaving)
                SectionLabel(text = "Symptoms")
                SymptomMultiSelectDropdown(
                    selected = state.selectedTags,
                    enabled = state.editorLoaded && !state.isSaving,
                    onToggle = onTagToggled,
                )
                if (state.selectedTags.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        SymptomTag.entries.filter { it in state.selectedTags }.forEach { tag ->
                            InputChip(
                                selected = true,
                                onClick = { onTagToggled(tag) },
                                enabled = !state.isSaving,
                                label = { Text(tag.displayLabel()) },
                                trailingIcon = { Icon(Icons.Filled.Close, contentDescription = "Remove ${tag.displayLabel()}") },
                            )
                        }
                    }
                }
                SectionLabel(text = "Note")
                OutlinedTextField(
                    value = state.note,
                    onValueChange = onNoteChanged,
                    placeholder = { Text("Optional…") },
                    enabled = state.editorLoaded && !state.isSaving,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (state.editorLoaded && hasDistinctSymptomNotes(state.history.filter { it.date == state.date })) {
                    Text(
                        text = "This day has different saved notes. Changing this field applies one note to every selected symptom. Leaving it unchanged keeps their saved notes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PetuInkMuted,
                    )
                }
                if (state.date.isAfter(state.today)) {
                    Text("Symptoms can be logged for today or earlier.", color = MaterialTheme.colorScheme.error)
                }
                state.saveError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            PetuPillButton(text = if (state.isSaving) "Saving…" else "Save", onClick = onSave, enabled = state.canSave)
        },
        dismissButton = { PetuOutlinedPillButton(text = "Cancel", onClick = onDismiss, enabled = !state.isSaving) },
    )
}

@Composable
private fun SymptomHistoryList(
    history: List<SymptomLog>,
    currentYear: Int,
    deletingDates: Set<LocalDate>,
    onDayClick: (LocalDate) -> Unit,
    onDayDeleted: (LocalDate) -> Unit,
) {
    if (history.isEmpty()) {
        Text(
            text = "No symptoms logged yet. Tap a date on the Period calendar to add symptoms.",
            style = MaterialTheme.typography.bodyMedium,
            color = PetuInkMuted,
        )
        return
    }

    val byDate = history.groupBy { it.date }.toSortedMap(compareByDescending<LocalDate> { it })
    PetuOutlineCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
        val days = byDate.entries.toList()
        days.forEachIndexed { index, (date, logs) ->
            PetuListRow(
                title = formatCycleHistoryDate(date, currentYear),
                subtitle = formatSymptomHistorySubtitle(logs),
                onClick = { onDayClick(date) },
                trailing = {
                    IconButton(onClick = { onDayDeleted(date) }, enabled = date !in deletingDates) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete logged symptoms", tint = MaterialTheme.colorScheme.error)
                    }
                },
            )
            if (index != days.lastIndex) PetuListDivider()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SymptomMultiSelectDropdown(
    selected: Set<SymptomTag>,
    enabled: Boolean,
    onToggle: (SymptomTag) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }

    ExposedDropdownMenuBox(
        expanded = expanded && enabled,
        onExpandedChange = { expanded = it && enabled },
        modifier = Modifier.fillMaxWidth(),
    ) {
        OutlinedTextField(
            value = "",
            onValueChange = {},
            readOnly = true,
            enabled = enabled,
            placeholder = { Text("Add symptoms") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded && enabled) },
            modifier = Modifier
                .menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled)
                .fillMaxWidth(),
        )
        ExposedDropdownMenu(
            expanded = expanded && enabled,
            onDismissRequest = { expanded = false },
        ) {
            SymptomTag.entries.forEach { tag ->
                DropdownMenuItem(
                    text = { Text(tag.displayLabel()) },
                    onClick = { onToggle(tag) },
                    leadingIcon = { Checkbox(checked = tag in selected, onCheckedChange = null) },
                )
            }
        }
    }
}
