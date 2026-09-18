package com.example.petu.feature.notes.ui.archive

import androidx.lifecycle.viewModelScope
import com.example.petu.core.ui.feedback.ActionFeedback
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.feature.notes.data.model.Note
import com.example.petu.feature.notes.domain.repository.NotesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

data class NotesArchiveUiState(val notes: List<Note> = emptyList())

@HiltViewModel
class NotesArchiveViewModel @Inject constructor(
    private val repository: NotesRepository,
    private val feedback: ActionFeedback,
) : PetuViewModel<NotesArchiveUiState, Nothing>(NotesArchiveUiState()) {

    init {
        viewModelScope.launch {
            repository.getArchivedNotes().collect { notes -> setState { copy(notes = notes) } }
        }
    }

    fun onRestore(id: Long) {
        viewModelScope.launch {
            repository.setArchived(id, archived = false)
            feedback.show("Note restored")
        }
    }
}
