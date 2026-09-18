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
    val note: String = "",
    /** Existing SymptomLog row id for each currently-logged tag on [date]. */
    val existingLogIdsByTag: Map<SymptomTag, Long> = emptyMap(),
    /** Every logged day, most recent first - lets the screen show a real history list
     * instead of only ever exposing whichever single date is currently selected above. */
    val history: List<SymptomLog> = emptyList(),
)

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
        setState { copy(date = date, selectedTags = emptySet(), note = "", existingLogIdsByTag = emptyMap()) }
        loadForDate(date)
    }

    fun onNoteChanged(note: String) = setState { copy(note = note) }

    /** A day can have more than one tag - each is its own SymptomLog row, sharing this day's note text. */
    fun onTagToggled(tag: SymptomTag) {
        val date = state.value.date
        val note = state.value.note
        viewModelScope.launch {
            toggleMutex.withLock {
                val existing = repository.getSymptomLogForDateAndTag(date, tag)
                if (existing != null) {
                    repository.deleteSymptomLog(existing.id)
                    feedback.show("Symptom removed")
                } else {
                    repository.upsertSymptomLog(SymptomLog(date = date, tag = tag, note = note.trim().ifEmpty { null }))
                    feedback.show("Symptom logged")
                }
            }
        }
    }

    /** Propagates the current note text to every already-logged tag for this date. */
    fun onNoteCommitted() {
        val current = state.value
        if (current.existingLogIdsByTag.isEmpty()) return
        viewModelScope.launch {
            current.existingLogIdsByTag.forEach { (tag, id) ->
                repository.upsertSymptomLog(
                    SymptomLog(id = id, date = current.date, tag = tag, note = current.note.trim().ifEmpty { null })
                )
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
                setState {
                    if (this.date != date) this else copy(
                        selectedTags = logs.map { it.tag }.toSet(),
                        note = logs.firstOrNull()?.note.orEmpty(),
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
