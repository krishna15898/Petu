package com.example.petu.feature.notes.ui.archive

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.petu.core.designsystem.components.PetuListDivider
import com.example.petu.core.designsystem.components.PetuListRow
import com.example.petu.core.designsystem.components.PetuOutlineCard
import com.example.petu.core.designsystem.components.PetuTopBar
import com.example.petu.core.designsystem.theme.PetuInkMuted
import com.example.petu.feature.notes.data.model.displayTitle
import com.example.petu.feature.notes.data.model.firstBodyLine

@Composable
fun NotesArchiveScreen(
    onNavigateBack: () -> Unit,
    onNavigateToNote: (Long) -> Unit,
    viewModel: NotesArchiveViewModel = hiltViewModel(),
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
            PetuTopBar(title = "Archive", onNavigateBack = onNavigateBack)

            if (uiState.notes.isEmpty()) {
                Text(
                    text = "No archived notes.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = PetuInkMuted,
                    modifier = Modifier.padding(top = 8.dp),
                )
            } else {
                PetuOutlineCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
                    uiState.notes.forEachIndexed { index, note ->
                        PetuListRow(
                            title = note.displayTitle(),
                            subtitle = if (note.title.isNotBlank()) note.firstBodyLine() else null,
                            onClick = { onNavigateToNote(note.id) },
                            trailing = {
                                TextButton(onClick = { viewModel.onRestore(note.id) }) { Text("Restore") }
                            },
                        )
                        if (index != uiState.notes.lastIndex) PetuListDivider()
                    }
                }
            }
        }
    }
}
