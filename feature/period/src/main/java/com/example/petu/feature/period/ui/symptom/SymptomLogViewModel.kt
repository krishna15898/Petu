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
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import javax.inject.Inject

data class SymptomLogUiState(
    val date: LocalDate = LocalDate.now(),
    val selectedTags: Set<SymptomTag> = emptySet(),
    /** Unsaved text currently in the note field. */
    val note: String = "",
    /** Last note value persisted for this date. New tag rows inherit this, never [note]. */
    val savedNote: String? = null,
    /** Prevents DB emissions from repopulating a draft that was intentionally cleared after save. */
    val noteLoaded: Boolean = false,
    /** Existing SymptomLog row id for each currently-logged tag on [date]. */
    val existingLogIdsByTag: Map<SymptomTag, Long> = emptyMap(),
    /** Every logged day, most recent first - lets the screen show a real history list
     * instead of only ever exposing whichever single date is currently selected above. */
    val history: List<SymptomLog> = emptyList(),
) {
    val canSaveNote: Boolean
        get() =
            selectedTags.isNotEmpty() &&
                note.trim().ifEmpty { null } != savedNote
}

@HiltViewModel
class SymptomLogViewModel @Inject constructor(
    private val repository: PeriodRepository,
    private val savedStateHandle: SavedStateHandle,
    private val feedback: ActionFeedback,
) : PetuViewModel<SymptomLogUiState, Nothing>(SymptomLogUiState()) {

    private var loadJob: Job? = null

    /** Guards onTagToggled's read-decide-write section. The picker is a multi-select
     * dropdown that deliberately stays open across taps so several tags can be picked in
     * one go - without this, two taps issued before the first's DB write round-trips back
     * through [state] (which is how existingLogIdsByTag gets refreshed) both see the same
     * stale "not logged yet" snapshot and both insert, leaving a duplicate row that a later
     * single toggle-off can't fully clear (only one of the two ids gets deleted, so the tag
     * silently stays logged). Serializing + re-reading fresh from the DB right before acting
     * closes that race regardless of tap speed. */
    private val toggleMutex = Mutex()

    init {
        val route = savedStateHandle.toRoute<PeriodSymptomLogRoute>()
        onDateSelected(route.initialDate(savedStateHandle[SELECTED_DATE_KEY]))
        viewModelScope.launch {
            repository.getAllSymptomLogs().collect { logs -> setState { copy(history = logs) } }
        }
    }

    fun onDateSelected(date: LocalDate) {
        savedStateHandle[SELECTED_DATE_KEY] = date.toEpochDay()
        // Never carry the previous day's tags, row IDs or note into a new day's
        // write while its database flow is still loading.
        setState {
            copy(
                date = date,
                selectedTags = emptySet(),
                note = "",
                savedNote = null,
                noteLoaded = false,
                existingLogIdsByTag = emptyMap(),
            )
        }
        loadForDate(date)
    }

    fun onNoteChanged(note: String) = setState {
        // A user draft wins over a late DB emission for the newly selected day.
        copy(note = note, noteLoaded = true)
    }

    /** A day can have more than one tag - each is its own SymptomLog row, sharing this day's note text. */
    fun onTagToggled(tag: SymptomTag) {
        val current = state.value
        val date = current.date
        val committedNote = current.savedNote
        viewModelScope.launch {
            toggleMutex.withLock {
                val existing = repository.getSymptomLogForDateAndTag(date, tag)
                if (existing != null) {
                    repository.deleteSymptomLog(existing.id)
                    feedback.show("Symptom removed")
                } else {
                    // Selecting a symptom must never implicitly commit whatever is
                    // currently typed in the note box. Only the explicit Save note
                    // action changes the persisted note for the day.
                    repository.upsertSymptomLog(SymptomLog(date = date, tag = tag, note = committedNote))
                    feedback.show("Symptom logged")
                }
            }
        }
    }

    /** Propagates the current draft note to every already-logged tag for this date. */
    fun onNoteCommitted() {
        val current = state.value
        if (!current.canSaveNote) return
        val committedNote = current.note.trim().ifEmpty { null }
        viewModelScope.launch {
            current.existingLogIdsByTag.forEach { (tag, id) ->
                repository.upsertSymptomLog(
                    SymptomLog(id = id, date = current.date, tag = tag, note = committedNote),
                )
            }
            // Treat Save like a submission: history keeps the saved text, while the
            // editor clears so the user can immediately enter a fresh replacement.
            setState {
                if (date != current.date) this
                else copy(note = "", savedNote = committedNote, noteLoaded = true)
            }
            feedback.show("Symptom note saved")
        }
    }

    fun onHistoryEntryDeleted(id: Long) {
        viewModelScope.launch {
            repository.deleteSymptomLog(id)
            feedback.show("Logged symptom deleted")
        }
    }

    private fun loadForDate(date: LocalDate) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            repository.getSymptomLogsForDate(date).collect { logs ->
                val persistedNote = logs.firstOrNull { !it.note.isNullOrBlank() }?.note
                setState {
                    if (this.date != date) this else copy(
                        selectedTags = logs.map { it.tag }.toSet(),
                        note = if (noteLoaded) note else persistedNote.orEmpty(),
                        savedNote = persistedNote,
                        noteLoaded = true,
                        existingLogIdsByTag = logs.associate { it.tag to it.id },
                    )
                }
            }
        }
    }

    private companion object {
        const val SELECTED_DATE_KEY = "symptom.selectedDateEpochDay"
    }
}
