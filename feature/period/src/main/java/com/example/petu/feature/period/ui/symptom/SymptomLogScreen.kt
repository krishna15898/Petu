package com.example.petu.feature.period.ui.symptom

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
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
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SymptomLogScreen(
    onNavigateBack: () -> Unit,
    viewModel: SymptomLogViewModel = hiltViewModel(),
) {
    val uiState by viewModel.state.collectAsState()
    var showDatePicker by remember { mutableStateOf(false) }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = uiState.date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    showDatePicker = false
                    datePickerState.selectedDateMillis?.let { millis ->
                        viewModel.onDateSelected(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate())
                    }
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancel") } },
        ) {
            DatePicker(state = datePickerState)
        }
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
            PetuTopBar(title = "Symptom log", onNavigateBack = onNavigateBack)

            PetuPillButton(text = uiState.date.toString(), onClick = { showDatePicker = true })

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel(text = "Symptoms")
                SymptomMultiSelectDropdown(selected = uiState.selectedTags, onToggle = viewModel::onTagToggled)
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel(text = "Note")
                OutlinedTextField(
                    value = uiState.note,
                    onValueChange = viewModel::onNoteChanged,
                    placeholder = { Text("Optional…") },
                    modifier = Modifier.fillMaxWidth(),
                )
                if (uiState.selectedTags.isNotEmpty()) {
                    PetuOutlinedPillButton(text = "Save note", onClick = viewModel::onNoteCommitted)
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel(text = "History")
                SymptomHistoryList(
                    history = uiState.history,
                    onDayClick = viewModel::onDateSelected,
                    onDayDeleted = { ids -> ids.forEach(viewModel::onHistoryEntryDeleted) },
                )
            }
        }
    }
}

@Composable
private fun SymptomHistoryList(
    history: List<SymptomLog>,
    onDayClick: (LocalDate) -> Unit,
    onDayDeleted: (List<Long>) -> Unit,
) {
    if (history.isEmpty()) {
        Text(
            text = "No symptoms logged yet.",
            style = MaterialTheme.typography.bodyMedium,
            color = PetuInkMuted,
        )
        return
    }

    val byDate = history.groupBy { it.date }.toSortedMap(compareByDescending<LocalDate> { it })
    PetuOutlineCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
        val days = byDate.entries.toList()
        days.forEachIndexed { index, (date, logs) ->
            val note = logs.firstOrNull { !it.note.isNullOrBlank() }?.note
            PetuListRow(
                title = date.toString(),
                subtitle = logs.joinToString(", ") { it.tag.displayLabel() } + (note?.let { " · $it" } ?: ""),
                onClick = { onDayClick(date) },
                trailing = {
                    IconButton(onClick = { onDayDeleted(logs.map { it.id }) }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Delete logged symptoms", tint = MaterialTheme.colorScheme.error)
                    }
                },
            )
            if (index != days.lastIndex) PetuListDivider()
        }
    }
}

/**
 * A multi-select dropdown, not a horizontally-scrolling chip row - the menu stays
 * open across taps (nothing here calls `expanded = false` from a tag toggle) so
 * multiple symptoms can be picked in one open/close cycle, closing only on an
 * explicit outside tap/dismiss.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SymptomMultiSelectDropdown(
    selected: Set<SymptomTag>,
    onToggle: (SymptomTag) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val summary = selected.joinToString(", ") { it.displayLabel() }

    ExposedDropdownMenuBox(
        expanded = expanded,
        onExpandedChange = { expanded = it },
        modifier = Modifier.fillMaxWidth(),
    ) {
        OutlinedTextField(
            value = summary,
            onValueChange = {},
            readOnly = true,
            placeholder = { Text("Select symptoms") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .menuAnchor(MenuAnchorType.Companion.PrimaryEditable, true)
                .fillMaxWidth(),
        )
        ExposedDropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            SymptomTag.entries.forEach { tag ->
                DropdownMenuItem(
                    text = { Text(tag.displayLabel()) },
                    onClick = { onToggle(tag) },
                    leadingIcon = {
                        Checkbox(checked = tag in selected, onCheckedChange = { onToggle(tag) })
                    },
                )
            }
        }
    }
}

private fun SymptomTag.displayLabel(): String =
    name.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
