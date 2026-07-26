package com.example.petu.feature.todo.ui.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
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
import com.example.petu.core.designsystem.components.SectionLabel
import com.example.petu.core.designsystem.theme.PetuInkMuted
import com.example.petu.core.ui.mvi.CollectEffects
import com.example.petu.feature.todo.data.model.Priority
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.TextStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodoEditorScreen(
    onNavigateBack: () -> Unit,
    viewModel: TodoEditorViewModel = hiltViewModel(),
) {
    val uiState by viewModel.state.collectAsState()

    CollectEffects(viewModel) { effect ->
        when (effect) {
            TodoEditorEffect.NavigateBack -> onNavigateBack()
        }
    }

    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = uiState.dueDate
                ?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    showDatePicker = false
                    datePickerState.selectedDateMillis?.let { millis ->
                        val date = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                        viewModel.onDueDateSelected(date)
                    }
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancel") } },
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showTimePicker) {
        val timePickerState = rememberTimePickerState(
            initialHour = uiState.dueTime?.hour ?: 9,
            initialMinute = uiState.dueTime?.minute ?: 0,
        )
        AlertDialog(
            onDismissRequest = { showTimePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    showTimePicker = false
                    viewModel.onDueTimeSelected(LocalTime.of(timePickerState.hour, timePickerState.minute))
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showTimePicker = false }) { Text("Cancel") } },
            text = { TimePicker(state = timePickerState) },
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
                title = if (uiState.isEditingExisting) "Edit Task" else "New Task",
                onNavigateBack = onNavigateBack,
                actions = {
                    if (uiState.isEditingExisting) {
                        IconButton(onClick = viewModel::onDeleteClicked) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete task", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                },
            )

            OutlinedTextField(
                value = uiState.title,
                onValueChange = viewModel::onTitleChanged,
                label = { Text("Title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = uiState.notes,
                onValueChange = viewModel::onNotesChanged,
                label = { Text("Notes") },
                modifier = Modifier.fillMaxWidth(),
            )

            if (uiState.taskLists.size > 1) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionLabel(text = "List")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        uiState.taskLists.forEach { list ->
                            FilterChip(
                                selected = uiState.listId == list.id,
                                onClick = { viewModel.onListSelected(list.id) },
                                label = { Text(list.name) },
                            )
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel(text = "Due")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PetuPillButton(
                        text = uiState.dueDate?.toString() ?: "Set date",
                        onClick = { showDatePicker = true },
                    )
                    if (uiState.dueDate != null) {
                        PetuPillButton(
                            text = uiState.dueTime?.toString() ?: "Set time",
                            onClick = { showTimePicker = true },
                        )
                        TextButton(onClick = { viewModel.onDueDateSelected(null) }) { Text("Clear") }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel(text = "Priority")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Priority.entries.forEach { priority ->
                        FilterChip(
                            selected = uiState.priority == priority,
                            onClick = { viewModel.onPrioritySelected(priority) },
                            label = { Text(priority.name.lowercase().replaceFirstChar { it.uppercase() }) },
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel(text = "Repeat")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = uiState.recurrenceType == null,
                        onClick = { viewModel.onRecurrenceTypeSelected(null) },
                        label = { Text("None") },
                    )
                    RecurrenceType.entries.forEach { type ->
                        FilterChip(
                            selected = uiState.recurrenceType == type,
                            onClick = { viewModel.onRecurrenceTypeSelected(type) },
                            label = { Text(type.name.lowercase().replaceFirstChar { it.uppercase() }) },
                        )
                    }
                }
                if (uiState.recurrenceType == RecurrenceType.WEEKLY) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DayOfWeek.values().forEach { day ->
                            FilterChip(
                                selected = day in uiState.recurrenceWeeklyDays,
                                onClick = { viewModel.onWeeklyDayToggled(day) },
                                label = { Text(day.getDisplayName(TextStyle.SHORT, Locale.getDefault())) },
                            )
                        }
                    }
                }
                if (uiState.recurrenceType == RecurrenceType.MONTHLY) {
                    OutlinedTextField(
                        value = uiState.recurrenceMonthlyDay.toString(),
                        onValueChange = { it.toIntOrNull()?.let(viewModel::onMonthlyDayChanged) },
                        label = { Text("Day of month") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SectionLabel(text = "Reminder")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReminderOffset.entries.forEach { offset ->
                        FilterChip(
                            selected = uiState.reminderOffset == offset,
                            onClick = { viewModel.onReminderOffsetSelected(offset) },
                            label = { Text(offset.label) },
                        )
                    }
                }
            }

            if (!uiState.canSave && uiState.isLoaded) {
                Text(
                    text = "Title and a list are required.",
                    style = MaterialTheme.typography.labelSmall,
                    color = PetuInkMuted,
                )
            }

            Button(
                onClick = viewModel::onSave,
                enabled = uiState.canSave,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (uiState.isEditingExisting) "Save" else "Add task")
            }
        }
    }
}
