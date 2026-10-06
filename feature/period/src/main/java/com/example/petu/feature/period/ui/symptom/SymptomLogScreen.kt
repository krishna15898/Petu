package com.example.petu.feature.period.ui.symptom

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.petu.core.designsystem.components.PetuDatePickerDialog
import com.example.petu.core.designsystem.components.PetuListDivider
import com.example.petu.core.designsystem.components.PetuListRow
import com.example.petu.core.designsystem.components.PetuOutlineCard
import com.example.petu.core.designsystem.components.PetuPillButton
import com.example.petu.core.designsystem.components.PetuTopBar
import com.example.petu.core.designsystem.components.SectionLabel
import com.example.petu.core.designsystem.theme.PetuInkMuted
import com.example.petu.feature.period.data.model.SymptomLog
import com.example.petu.feature.period.data.model.SymptomTag
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SymptomLogScreen(
    onNavigateBack: () -> Unit,
    viewModel: SymptomLogViewModel = hiltViewModel(),
) {
    val uiState by viewModel.state.collectAsStateWithLifecycle()
    var showDatePicker by remember { mutableStateOf(false) }

    if (showDatePicker) {
        PetuDatePickerDialog(
            initialDate = uiState.date,
            onDismiss = { showDatePicker = false },
            onDateSelected = { date ->
                showDatePicker = false
                viewModel.onEditorDateSelected(date)
            },
        )
    }

    if (uiState.isEditorOpen) {
        AlertDialog(
            onDismissRequest = viewModel::onDismissEditor,
            title = { Text("Log symptom") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    PetuPillButton(
                        text = uiState.date.toString(),
                        onClick = { showDatePicker = true },
                        enabled = !uiState.isSaving,
                    )
                    SectionLabel(text = "Symptoms")
                    SymptomMultiSelectDropdown(
                        selected = uiState.selectedTags,
                        enabled = !uiState.isSaving,
                        onToggle = viewModel::onTagToggled,
                    )
                    SelectedSymptomsList(
                        selected = uiState.selectedTags,
                        enabled = !uiState.isSaving,
                        onRemove = viewModel::onTagToggled,
                    )
                    SectionLabel(text = "Note")
                    OutlinedTextField(
                        value = uiState.note,
                        onValueChange = viewModel::onNoteChanged,
                        placeholder = { Text("Optional…") },
                        enabled = !uiState.isSaving,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = viewModel::onSave, enabled = uiState.canSave) {
                    Text(if (uiState.isSaving) "Saving…" else "Save")
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::onDismissEditor, enabled = !uiState.isSaving) {
                    Text("Cancel")
                }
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
            PetuPillButton(
                text = "Log symptom",
                onClick = { viewModel.onStartLogging() },
                modifier = Modifier.fillMaxWidth(),
            )
            SectionLabel(text = "History")
            SymptomHistoryList(
                history = uiState.history,
                onDayClick = viewModel::onStartLogging,
                onDayDeleted = viewModel::onHistoryDayDeleted,
            )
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
    PetuOutlineCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
    ) {
        val days = byDate.entries.toList()
        days.forEachIndexed { index, (date, logs) ->
            val note = logs.firstOrNull { !it.note.isNullOrBlank() }?.note
            PetuListRow(
                title = date.toString(),
                subtitle = logs.joinToString(", ") { it.tag.displayLabel() } + (note?.let { " · $it" } ?: ""),
                onClick = { onDayClick(date) },
                trailing = {
                    IconButton(onClick = { onDayDeleted(logs.map { it.id }) }) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = "Delete logged symptoms",
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                },
            )
            if (index != days.lastIndex) PetuListDivider()
        }
    }
}

@Composable
private fun SelectedSymptomsList(
    selected: Set<SymptomTag>,
    enabled: Boolean,
    onRemove: (SymptomTag) -> Unit,
) {
    if (selected.isEmpty()) {
        Text("No symptoms selected yet.", style = MaterialTheme.typography.bodySmall, color = PetuInkMuted)
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        selected.sortedBy { it.ordinal }.forEach { tag ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(tag.displayLabel(), modifier = Modifier.weight(1f))
                TextButton(onClick = { onRemove(tag) }, enabled = enabled) { Text("Remove") }
            }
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
        expanded = expanded,
        onExpandedChange = { if (enabled) expanded = it },
        modifier = Modifier.fillMaxWidth(),
    ) {
        OutlinedTextField(
            value = "",
            onValueChange = {},
            readOnly = true,
            enabled = enabled,
            placeholder = { Text("Select symptoms") },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            modifier = Modifier
                .menuAnchor(MenuAnchorType.PrimaryNotEditable)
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
                    leadingIcon = { Checkbox(checked = tag in selected, onCheckedChange = null) },
                )
            }
        }
    }
}

private fun SymptomTag.displayLabel(): String =
    name.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
