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
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class SymptomLogUiState(
    val date: LocalDate = LocalDate.now(),
    val selectedTags: Set<SymptomTag> = emptySet(),
    val note: String = "",
    val history: List<SymptomLog> = emptyList(),
    val isEditorOpen: Boolean = false,
    val isSaving: Boolean = false,
) {
    val canSave: Boolean get() = selectedTags.isNotEmpty() && !isSaving
}

@HiltViewModel
class SymptomLogViewModel @Inject constructor(
    private val repository: PeriodRepository,
    private val savedStateHandle: SavedStateHandle,
    private val feedback: ActionFeedback,
) : PetuViewModel<SymptomLogUiState, Nothing>(SymptomLogUiState()) {

    private val saveMutex = Mutex()
    private var editorLoadJob: Job? = null

    init {
        val route = savedStateHandle.toRoute<PeriodSymptomLogRoute>()
        val initialDate = route.initialDate(savedStateHandle[SELECTED_DATE_KEY])
        setState { copy(date = initialDate) }
        if (route.openEditor) onStartLogging(initialDate)

        viewModelScope.launch {
            repository.getAllSymptomLogs().collect { logs ->
                setState { copy(history = logs) }
            }
        }
    }

    fun onStartLogging(date: LocalDate = state.value.date) {
        savedStateHandle[SELECTED_DATE_KEY] = date.toEpochDay()
        editorLoadJob?.cancel()
        editorLoadJob = viewModelScope.launch {
            val logs = repository.getSymptomLogsForDate(date).first()
            val persistedNote = logs.firstOrNull { !it.note.isNullOrBlank() }?.note.orEmpty()
            setState {
                copy(
                    date = date,
                    selectedTags = logs.map { it.tag }.toSet(),
                    note = persistedNote,
                    isEditorOpen = true,
                    isSaving = false,
                )
            }
        }
    }

    fun onEditorDateSelected(date: LocalDate) = onStartLogging(date)

    fun onDismissEditor() {
        if (state.value.isSaving) return
        editorLoadJob?.cancel()
        editorLoadJob = null
        setState { copy(isEditorOpen = false) }
    }

    fun onTagToggled(tag: SymptomTag) = setState {
        if (!isEditorOpen || isSaving) {
            this
        } else {
            copy(selectedTags = if (tag in selectedTags) selectedTags - tag else selectedTags + tag)
        }
    }

    fun onNoteChanged(note: String) = setState {
        if (!isEditorOpen || isSaving) this else copy(note = note)
    }

    /**
     * Dropdown taps only change this in-memory draft. Persistence happens once here,
     * after the explicit Save tap, so selecting a symptom can never save a note.
     */
    fun onSave() {
        val snapshot = state.value
        if (!snapshot.canSave) return
        setState { copy(isSaving = true) }

        viewModelScope.launch {
            saveMutex.withLock {
                val existing = repository.getSymptomLogsForDate(snapshot.date).first()
                val byTag = existing.associateBy { it.tag }
                val note = snapshot.note.trim().ifEmpty { null }

                existing
                    .filter { it.tag !in snapshot.selectedTags }
                    .forEach { repository.deleteSymptomLog(it.id) }

                snapshot.selectedTags.forEach { tag ->
                    repository.upsertSymptomLog(
                        SymptomLog(
                            id = byTag[tag]?.id ?: 0,
                            date = snapshot.date,
                            tag = tag,
                            note = note,
                        ),
                    )
                }
            }

            setState {
                if (date == snapshot.date) copy(isEditorOpen = false, isSaving = false)
                else copy(isSaving = false)
            }
            feedback.show("Symptoms saved")
        }
    }

    fun onHistoryDayDeleted(ids: List<Long>) {
        if (ids.isEmpty()) return
        viewModelScope.launch {
            ids.forEach { repository.deleteSymptomLog(it) }
            feedback.show("Logged symptoms deleted")
        }
    }

    private companion object {
        const val SELECTED_DATE_KEY = "symptom.selectedDateEpochDay"
    }
}
