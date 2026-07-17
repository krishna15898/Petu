package com.example.petu.feature.notes.ui.editor

import androidx.lifecycle.viewModelScope
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.feature.notes.data.model.Note
import com.example.petu.feature.notes.domain.repository.NotesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject

data class NoteEditorUiState(
    val noteId: Long? = null,
    val title: String = "",
    val body: String = "",
    val isPinned: Boolean = false,
    val isArchived: Boolean = false,
    val isEditing: Boolean = false,
    val isLoaded: Boolean = false,
) {
    val isEditingExisting: Boolean get() = noteId != null
}

sealed interface NoteEditorEffect {
    data object NavigateBack : NoteEditorEffect
    data class ShareText(val text: String) : NoteEditorEffect
}

private const val AUTOSAVE_DELAY_MS = 800L

@HiltViewModel
class NoteEditorViewModel @Inject constructor(
    private val repository: NotesRepository,
) : PetuViewModel<NoteEditorUiState, NoteEditorEffect>(NoteEditorUiState()) {

    private var autosaveJob: Job? = null

    fun load(noteId: Long?) {
        viewModelScope.launch {
            val existing = noteId?.let { repository.getNoteById(it) }
            if (existing != null) {
                setState {
                    copy(
                        noteId = existing.id,
                        title = existing.title,
                        body = existing.body,
                        isPinned = existing.isPinned,
                        isArchived = existing.isArchived,
                        isEditing = false,
                        isLoaded = true,
                    )
                }
            } else {
                // New note - nothing to view yet, so start straight in edit mode.
                setState { copy(isEditing = true, isLoaded = true) }
            }
        }
    }

    fun onTitleChanged(title: String) {
        setState { copy(title = title) }
        scheduleAutosave()
    }

    fun onBodyChanged(body: String) {
        setState { copy(body = body) }
        scheduleAutosave()
    }

    fun onEnterEditMode() = setState { copy(isEditing = true) }

    fun onExitEditMode() {
        setState { copy(isEditing = false) }
        autosaveJob?.cancel()
        saveNow()
    }

    fun onPinToggled() {
        val pinned = !state.value.isPinned
        setState { copy(isPinned = pinned) }
        val id = state.value.noteId
        if (id != null) viewModelScope.launch { repository.setPinned(id, pinned) }
    }

    fun onArchiveToggled() {
        val id = state.value.noteId ?: return
        viewModelScope.launch {
            repository.setArchived(id, !state.value.isArchived)
            sendEffect(NoteEditorEffect.NavigateBack)
        }
    }

    fun onDeleteClicked() {
        val id = state.value.noteId ?: return
        viewModelScope.launch {
            repository.deleteNote(id)
            sendEffect(NoteEditorEffect.NavigateBack)
        }
    }

    fun onShareClicked() {
        val current = state.value
        val text = if (current.title.isBlank()) current.body else "${current.title}\n\n${current.body}"
        sendEffect(NoteEditorEffect.ShareText(text))
    }

    fun onNavigateBackRequested() {
        autosaveJob?.cancel()
        saveNow()
        sendEffect(NoteEditorEffect.NavigateBack)
    }

    private fun scheduleAutosave() {
        autosaveJob?.cancel()
        autosaveJob = viewModelScope.launch {
            delay(AUTOSAVE_DELAY_MS)
            saveNow()
        }
    }

    private fun saveNow() {
        val current = state.value
        if (!current.isLoaded) return
        if (current.title.isBlank() && current.body.isBlank()) return
        viewModelScope.launch {
            val now = Instant.now()
            val existing = current.noteId?.let { repository.getNoteById(it) }
            val note = Note(
                id = current.noteId ?: 0,
                title = current.title.trim(),
                body = current.body,
                isPinned = current.isPinned,
                isArchived = current.isArchived,
                createdAt = existing?.createdAt ?: now,
                updatedAt = now,
            )
            val savedId = repository.upsertNote(note)
            if (current.noteId == null) setState { copy(noteId = savedId) }
        }
    }
}
