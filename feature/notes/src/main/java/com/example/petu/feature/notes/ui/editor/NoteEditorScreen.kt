package com.example.petu.feature.notes.ui.editor

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Unarchive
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.petu.core.designsystem.components.PetuOutlinedPillButton
import com.example.petu.core.designsystem.components.PetuTopBar
import com.example.petu.core.ui.mvi.CollectEffects

@Composable
fun NoteEditorScreen(
    onNavigateBack: () -> Unit,
    viewModel: NoteEditorViewModel = hiltViewModel(),
) {
    val uiState by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    CollectEffects(viewModel) { effect ->
        when (effect) {
            NoteEditorEffect.NavigateBack -> onNavigateBack()
            is NoteEditorEffect.ShareText -> {
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, effect.text)
                }
                context.startActivity(Intent.createChooser(intent, "Share note"))
            }
        }
    }

    if (!uiState.isLoaded) return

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
                title = if (uiState.isEditingExisting) "Note" else "New Note",
                onNavigateBack = viewModel::onNavigateBackRequested,
                actions = {
                    IconButton(onClick = viewModel::onPinToggled) {
                        Icon(
                            imageVector = if (uiState.isPinned) Icons.Filled.Star else Icons.Filled.StarBorder,
                            contentDescription = if (uiState.isPinned) "Unpin" else "Pin",
                        )
                    }
                    if (uiState.isEditingExisting) {
                        IconButton(onClick = viewModel::onShareClicked) {
                            Icon(Icons.Filled.Share, contentDescription = "Share")
                        }
                        IconButton(onClick = viewModel::onArchiveToggled) {
                            Icon(
                                imageVector = if (uiState.isArchived) Icons.Filled.Unarchive else Icons.Filled.Archive,
                                contentDescription = if (uiState.isArchived) "Unarchive" else "Archive",
                            )
                        }
                        IconButton(onClick = viewModel::onDeleteClicked) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete note", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                },
            )

            if (uiState.isEditing) {
                OutlinedTextField(
                    value = uiState.title,
                    onValueChange = viewModel::onTitleChanged,
                    placeholder = { Text("Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = uiState.body,
                    onValueChange = viewModel::onBodyChanged,
                    placeholder = { Text("Write in markdown…") },
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )
                PetuOutlinedPillButton(text = "Done", onClick = viewModel::onExitEditMode)
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .clickable(onClick = viewModel::onEnterEditMode),
                ) {
                    if (uiState.title.isNotBlank()) {
                        Text(text = uiState.title, style = MaterialTheme.typography.headlineSmall)
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                    MarkdownText(markdown = uiState.body)
                }
            }
        }
    }
}
