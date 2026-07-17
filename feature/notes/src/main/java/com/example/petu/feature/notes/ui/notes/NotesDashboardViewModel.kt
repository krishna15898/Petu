package com.example.petu.feature.notes.ui.notes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.petu.feature.notes.data.model.displayTitle
import com.example.petu.feature.notes.data.model.firstBodyLine
import com.example.petu.feature.notes.domain.repository.NotesRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class NotesDashboardSummary(
    val title: String? = null,
    val preview: String? = null,
    val isPinned: Boolean = false,
)

@HiltViewModel
class NotesDashboardViewModel @Inject constructor(
    repository: NotesRepository,
) : ViewModel() {

    private val _summary = MutableStateFlow(NotesDashboardSummary())
    val summary = _summary.asStateFlow()

    init {
        viewModelScope.launch {
            // Already pinned-first, then reverse-chronological (see NoteDao.getActive).
            repository.getActiveNotes().collect { notes ->
                val note = notes.firstOrNull()
                _summary.value = NotesDashboardSummary(
                    title = note?.displayTitle(),
                    // Only show a preview line when it's not the same text the title fell back to.
                    preview = note?.takeIf { it.title.isNotBlank() }?.firstBodyLine(),
                    isPinned = note?.isPinned ?: false,
                )
            }
        }
    }
}
