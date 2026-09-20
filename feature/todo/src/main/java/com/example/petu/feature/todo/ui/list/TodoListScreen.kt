package com.example.petu.feature.todo.ui.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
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
import com.example.petu.core.designsystem.components.PetuTopBar
import com.example.petu.core.designsystem.theme.PetuInkMuted

@Composable
fun TodoListScreen(
    onNavigateBack: () -> Unit,
    onNavigateToTask: (Long) -> Unit,
    onNavigateToNewTask: () -> Unit,
    viewModel: TodoListViewModel = hiltViewModel(),
) {
    val uiState by viewModel.state.collectAsStateWithLifecycle()

    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(horizontal = 18.dp)
                .padding(top = 14.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            PetuTopBar(
                title = uiState.listName.ifEmpty { "List" },
                onNavigateBack = onNavigateBack,
                actions = { PetuOutlinedPillButton(text = "New task", onClick = onNavigateToNewTask) },
            )

            if (uiState.tasks.isEmpty()) {
                Text(
                    text = "Nothing in this list.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = PetuInkMuted,
                    modifier = Modifier.padding(top = 8.dp),
                )
            } else {
                PetuOutlineCard(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    uiState.tasks.forEachIndexed { index, task ->
                        PetuListRow(
                            title = task.title,
                            subtitle = task.notes,
                            onClick = { onNavigateToTask(task.id) },
                            trailing = {
                                Checkbox(checked = false, onCheckedChange = { viewModel.onToggleComplete(task.id) })
                            },
                        )
                        if (index != uiState.tasks.lastIndex) PetuListDivider()
                    }
                }
            }
        }
    }
}
