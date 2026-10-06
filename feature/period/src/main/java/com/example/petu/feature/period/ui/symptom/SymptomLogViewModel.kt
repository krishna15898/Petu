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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class SymptomLogUiState(
    val date: LocalDate = LocalDate.now(),
    val selectedTags: Set<SymptomTag> = emptySet(),
    val note: String = "",
    val existingLogsByTag: Map<SymptomTag, SymptomLog> = emptyMap(),
    val history: List<SymptomLog> = emptyList(),
    val editorOpen: Boolean = false,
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

    init {
        val route = savedStateHandle.toRoute<PeriodSymptomLogRoute>()
        val initialDate = route.initialDate(savedStateHandle[SELECTED_DATE_KEY])
        viewModelScope.launch {
            repository.getAllSymptomLogs().collect { logs ->
                setState { copy(history = logs) }
            }
        }
        if (route.dateEpochDay != null) {
            openEditor(initialDate)
        } else {
            setState { copy(date = initialDate) }
        }
    }

    fun onStartLogging() = openEditor(LocalDate.now())

    fun onHistoryDaySelected(date: LocalDate) = openEditor(date)

    fun onDateSelected(date: LocalDate) = openEditor(date)

    private fun openEditor(date: LocalDate) {
        savedStateHandle[SELECTED_DATE_KEY] = date.toEpochDay()
        setState {
            copy(
                date = date,
                selectedTags = emptySet(),
                note = "",
                existingLogsByTag = emptyMap(),
                editorOpen = true,
            )
        }
        viewModelScope.launch {
            val logs = repository.getSymptomLogsForDate(date).first()
            val savedNote = logs.firstOrNull { !it.note.isNullOrBlank() }?.note.orEmpty()
            setState {
                if (this.date != date || !editorOpen) this
                else copy(
                    selectedTags = logs.map { it.tag }.toSet(),
                    note = savedNote,
                    existingLogsByTag = logs.associateBy { it.tag },
                )
            }
        }
    }

    fun onDismissEditor() {
        setState {
            copy(
                editorOpen = false,
                selectedTags = emptySet(),
                note = "",
                existingLogsByTag = emptyMap(),
                isSaving = false,
            )
        }
    }

    fun onTagToggled(tag: SymptomTag) = setState {
        copy(
            selectedTags = if (tag in selectedTags) selectedTags - tag else selectedTags + tag,
        )
    }

    fun onNoteChanged(note: String) = setState { copy(note = note.take(1000)) }

    /**
     * The editor is a draft. Nothing is written while the user changes the dropdown
     * or note; all inserts/updates/deletes happen only after this explicit Save.
     */
    fun onSave() {
        val current = state.value
        if (!current.canSave) return
        setState { copy(isSaving = true) }
        viewModelScope.launch {
            try {
                val note = current.note.trim().ifEmpty { null }
                current.existingLogsByTag
                    .filterKeys { it !in current.selectedTags }
                    .values
                    .forEach { repository.deleteSymptomLog(it.id) }

                current.selectedTags.forEach { tag ->
                    val existing = current.existingLogsByTag[tag]
                    repository.upsertSymptomLog(
                        SymptomLog(
                            id = existing?.id ?: 0,
                            date = current.date,
                            tag = tag,
                            note = note,
                        ),
                    )
                }
                setState {
                    copy(
                        editorOpen = false,
                        selectedTags = emptySet(),
                        note = "",
                        existingLogsByTag = emptyMap(),
                        isSaving = false,
                    )
                }
                feedback.show("Symptoms saved")
            } catch (e: Exception) {
                setState { copy(isSaving = false) }
                feedback.show("Couldn't save symptoms. Please try again.")
            }
        }
    }

    fun onHistoryEntryDeleted(id: Long) {
        viewModelScope.launch {
            repository.deleteSymptomLog(id)
            feedback.show("Logged symptom deleted")
        }
    }

    private companion object {
        const val SELECTED_DATE_KEY = "symptom.selectedDateEpochDay"
    }
}
