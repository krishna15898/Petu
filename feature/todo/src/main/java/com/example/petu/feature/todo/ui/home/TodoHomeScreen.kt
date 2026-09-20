package com.example.petu.feature.todo.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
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
import com.example.petu.feature.todo.data.model.Task

@Composable
fun TodoHomeScreen(
    onNavigateBack: () -> Unit,
    onNavigateToList: (Long) -> Unit,
    onNavigateToTask: (Long) -> Unit,
    onNavigateToNewTask: () -> Unit,
    viewModel: TodoHomeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.state.collectAsStateWithLifecycle()

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 18.dp)
                .padding(top = 14.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            PetuTopBar(
                title = "Todo",
                onNavigateBack = onNavigateBack,
                actions = { PetuOutlinedPillButton(text = "New task", onClick = onNavigateToNewTask) },
            )

            if (uiState.taskLists.size > 1) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    uiState.taskLists.forEach { list ->
                        FilterChip(
                            selected = uiState.selectedListId == list.id,
                            onClick = { viewModel.onSelectList(list.id) },
                            label = { Text(list.name) },
                        )
                    }
                }
            }

            uiState.selectedListId?.let { listId ->
                PetuOutlinedPillButton(text = "View full list", onClick = { onNavigateToList(listId) })
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                OutlinedTextField(
                    value = uiState.quickAddText,
                    onValueChange = viewModel::onQuickAddTextChanged,
                    placeholder = { Text("Add a task…") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                PetuPillButton(text = "Add", onClick = viewModel::onQuickAddSubmit)
            }

            val isEmpty = uiState.overdue.isEmpty() && uiState.dueToday.isEmpty() && uiState.noDate.isEmpty()
            if (isEmpty) {
                Text(
                    text = "Nothing on your list. Add a task above.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = PetuInkMuted,
                    modifier = Modifier.padding(top = 8.dp),
                )
            } else {
                LazyColumn(
                    // weight(1f), not fillMaxSize() - this is a later child in a
                    // non-scrolling Column that already has sibling content (topbar,
                    // chips, quick-add row) above it. fillMaxSize() would ask for the
                    // full column height regardless of what siblings already used,
                    // pushing this list past the Column's actual bounds instead of
                    // correctly sharing the remaining space.
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    taskSection(label = "Overdue", tasks = uiState.overdue, onToggleComplete = viewModel::onToggleComplete, onTaskClick = onNavigateToTask)
                    taskSection(label = "Today", tasks = uiState.dueToday, onToggleComplete = viewModel::onToggleComplete, onTaskClick = onNavigateToTask)
                    taskSection(label = "No date", tasks = uiState.noDate, onToggleComplete = viewModel::onToggleComplete, onTaskClick = onNavigateToTask)
                }
            }
        }
    }
}

private fun LazyListScope.taskSection(
    label: String,
    tasks: List<Task>,
    onToggleComplete: (Long) -> Unit,
    onTaskClick: (Long) -> Unit,
) {
    if (tasks.isEmpty()) return
    item { SectionLabel(text = label, modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 4.dp)) }
    item {
        PetuOutlineCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
            tasks.forEachIndexed { index, task ->
                PetuListRow(
                    title = task.title,
                    subtitle = task.notes,
                    onClick = { onTaskClick(task.id) },
                    trailing = {
                        Checkbox(checked = false, onCheckedChange = { onToggleComplete(task.id) })
                    },
                )
                if (index != tasks.lastIndex) PetuListDivider()
            }
        }
    }
}
