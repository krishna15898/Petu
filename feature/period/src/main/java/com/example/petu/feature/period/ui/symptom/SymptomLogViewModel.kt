package com.example.petu.feature.period.ui.symptom

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.example.petu.core.ui.feedback.ActionFeedback
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.feature.period.data.model.SymptomLog
import com.example.petu.feature.period.data.model.SymptomTag
import com.example.petu.feature.period.domain.repository.PeriodRepository
import com.example.petu.feature.period.ui.navigation.PeriodSymptomLogRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class SymptomLogUiState(
    val date: LocalDate = LocalDate.now(),
    val editorOpen: Boolean = false,
    /** The entire editor is a draft: neither selection nor note writes until Save. */
    val selectedTags: Set<SymptomTag> = emptySet(),
    val note: String = "",
    val savedTags: Set<SymptomTag> = emptySet(),
    val editorLoaded: Boolean = false,
    val isSaving: Boolean = false,
    val saveError: String? = null,
    val history: List<SymptomLog> = emptyList(),
) {
    val canSave: Boolean
        get() = editorOpen && editorLoaded && !isSaving &&
            (selectedTags.isNotEmpty() || savedTags.isNotEmpty())
}

@HiltViewModel
class SymptomLogViewModel @Inject constructor(
    private val repository: PeriodRepository,
    private val savedStateHandle: SavedStateHandle,
    private val feedback: ActionFeedback,
) : PetuViewModel<SymptomLogUiState, Nothing>(SymptomLogUiState()) {

    private var loadJob: Job? = null

    init {
        val route = savedStateHandle.toRoute<PeriodSymptomLogRoute>()
        val date = route.initialDate(savedStateHandle[SELECTED_DATE_KEY])
        val editorOpen = savedStateHandle.get<Boolean>(EDITOR_OPEN_KEY) ?: route.openEditor
        setState { copy(date = date, editorOpen = editorOpen) }
        loadForDate(date)
        viewModelScope.launch {
            repository.getAllSymptomLogs().collect { logs -> setState { copy(history = logs) } }
        }
    }

    fun onOpenEditor(date: LocalDate = LocalDate.now()) {
        if (state.value.isSaving) return
        savedStateHandle[EDITOR_OPEN_KEY] = true
        setState { copy(editorOpen = true) }
        onDateSelected(date)
    }

    fun onEditorDismissed() {
        if (state.value.isSaving) return
        savedStateHandle[EDITOR_OPEN_KEY] = false
        setState {
            copy(editorOpen = false, selectedTags = emptySet(), note = "", editorLoaded = false, saveError = null)
        }
    }

    fun onDateSelected(date: LocalDate) {
        if (state.value.isSaving) return
        savedStateHandle[SELECTED_DATE_KEY] = date.toEpochDay()
        // Switching dates discards the previous draft and waits for this day's rows.
        setState {
            copy(
                date = date,
                selectedTags = emptySet(),
                note = "",
                savedTags = emptySet(),
                editorLoaded = false,
                saveError = null,
            )
        }
        loadForDate(date)
    }

    fun onNoteChanged(note: String) = setState {
        if (!editorOpen || !editorLoaded || isSaving) this else copy(note = note, saveError = null)
    }

    fun onTagToggled(tag: SymptomTag) = setState {
        if (!editorOpen || !editorLoaded || isSaving) this else copy(
            selectedTags = if (tag in selectedTags) selectedTags - tag else selectedTags + tag,
            saveError = null,
        )
    }

    fun onSave() {
        val draft = state.value
        if (!draft.canSave) return
        // Guard immediately, so rapid Save taps cannot submit the same draft twice.
        setState { copy(isSaving = true, saveError = null) }
        viewModelScope.launch {
            try {
                repository.saveSymptomLogsForDate(draft.date, draft.selectedTags, draft.note.trim().ifEmpty { null })
                savedStateHandle[EDITOR_OPEN_KEY] = false
                setState {
                    copy(editorOpen = false, selectedTags = emptySet(), note = "", editorLoaded = false, isSaving = false)
                }
                feedback.show("Symptoms saved")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                setState { copy(isSaving = false, saveError = "Couldn't save symptoms. Please try again.") }
            }
        }
    }

    fun onHistoryDayDeleted(date: LocalDate) {
        viewModelScope.launch {
            repository.saveSymptomLogsForDate(date, emptySet(), null)
            feedback.show("Logged symptoms deleted")
        }
    }

    private fun loadForDate(date: LocalDate) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            repository.getSymptomLogsForDate(date).collect { logs ->
                val tags = logs.map { it.tag }.toSet()
                val persistedNote = logs.firstOrNull { !it.note.isNullOrBlank() }?.note.orEmpty()
                setState {
                    if (this.date != date) this else copy(
                        // Live history/backup emissions cannot overwrite unsaved edits.
                        selectedTags = if (editorLoaded) selectedTags else tags,
                        note = if (editorLoaded) note else persistedNote,
                        savedTags = tags,
                        editorLoaded = true,
                    )
                }
            }
        }
    }

    private companion object {
        const val SELECTED_DATE_KEY = "symptom.selectedDateEpochDay"
        const val EDITOR_OPEN_KEY = "symptom.editorOpen"
    }
}
