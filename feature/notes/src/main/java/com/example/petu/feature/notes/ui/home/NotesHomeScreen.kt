package com.example.petu.feature.notes.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.example.petu.core.designsystem.components.PetuTopBar
import com.example.petu.core.designsystem.components.SectionLabel
import com.example.petu.core.designsystem.theme.PetuInkMuted
import com.example.petu.feature.notes.data.model.Note
import com.example.petu.feature.notes.data.model.displayTitle
import com.example.petu.feature.notes.data.model.firstBodyLine

@Composable
fun NotesHomeScreen(
    onNavigateBack: () -> Unit,
    onNavigateToNote: (Long) -> Unit,
    onNavigateToNewNote: () -> Unit,
    onNavigateToArchive: () -> Unit,
    viewModel: NotesHomeViewModel = hiltViewModel(),
) {
    val uiState by viewModel.state.collectAsStateWithLifecycle()

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = onNavigateToNewNote,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ) {
                Icon(Icons.Filled.Add, contentDescription = "New note")
            }
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 18.dp)
                .padding(top = 14.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            PetuTopBar(
                title = "Notes",
                onNavigateBack = onNavigateBack,
                actions = {
                    IconButton(onClick = onNavigateToArchive) {
                        Icon(Icons.Filled.Archive, contentDescription = "Archive")
                    }
                },
            )

            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = viewModel::onSearchQueryChanged,
                placeholder = { Text("Search notes…") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            val isEmpty = uiState.pinned.isEmpty() && uiState.others.isEmpty()
            if (isEmpty) {
                Text(
                    text = if (uiState.isSearching) "No notes match." else "No notes yet. Tap + to add one.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = PetuInkMuted,
                    modifier = Modifier.padding(top = 8.dp),
                )
            } else {
                LazyColumn(
                    // weight(1f), not fillMaxSize() - this is a later child in a
                    // non-scrolling Column that already has sibling content (topbar,
                    // search field) above it; fillMaxSize() would claim the full
                    // column height regardless, pushing the list past the Column's
                    // actual bounds instead of sharing the remaining space correctly.
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    noteSection(label = "Pinned", notes = uiState.pinned, onNoteClick = onNavigateToNote)
                    noteSection(
                        label = if (uiState.isSearching) "Results" else "Notes",
                        notes = uiState.others,
                        onNoteClick = onNavigateToNote,
                    )
                }
            }
        }
    }
}

private fun LazyListScope.noteSection(label: String, notes: List<Note>, onNoteClick: (Long) -> Unit) {
    if (notes.isEmpty()) return
    item { SectionLabel(text = label, modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 4.dp)) }
    item {
        PetuOutlineCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp)) {
            notes.forEachIndexed { index, note ->
                PetuListRow(
                    title = note.displayTitle(),
                    subtitle = if (note.title.isNotBlank()) note.firstBodyLine() else null,
                    onClick = { onNoteClick(note.id) },
                )
                if (index != notes.lastIndex) PetuListDivider()
            }
        }
    }
}
