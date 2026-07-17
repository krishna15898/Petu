package com.example.petu.feature.period.ui.symptom

import androidx.lifecycle.viewModelScope
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.feature.period.data.model.SymptomLog
import com.example.petu.feature.period.data.model.SymptomTag
import com.example.petu.feature.period.domain.repository.PeriodRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class SymptomLogUiState(
    val date: LocalDate = LocalDate.now(),
    val selectedTags: Set<SymptomTag> = emptySet(),
    val note: String = "",
    /** Existing SymptomLog row id for each currently-logged tag on [date]. */
    val existingLogIdsByTag: Map<SymptomTag, Long> = emptyMap(),
)

@HiltViewModel
class SymptomLogViewModel @Inject constructor(
    private val repository: PeriodRepository,
) : PetuViewModel<SymptomLogUiState, Nothing>(SymptomLogUiState()) {

    private var loadJob: Job? = null

    init {
        loadForDate(LocalDate.now())
    }

    fun onDateSelected(date: LocalDate) {
        setState { copy(date = date) }
        loadForDate(date)
    }

    fun onNoteChanged(note: String) = setState { copy(note = note) }

    /** A day can have more than one tag - each is its own SymptomLog row, sharing this day's note text. */
    fun onTagToggled(tag: SymptomTag) {
        val current = state.value
        val existingId = current.existingLogIdsByTag[tag]
        viewModelScope.launch {
            if (existingId != null) {
                repository.deleteSymptomLog(existingId)
            } else {
                repository.upsertSymptomLog(
                    SymptomLog(date = current.date, tag = tag, note = current.note.trim().ifEmpty { null })
                )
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
        }
    }

    private fun loadForDate(date: LocalDate) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            repository.getSymptomLogsForDate(date).collect { logs ->
                setState {
                    copy(
                        selectedTags = logs.map { it.tag }.toSet(),
                        note = logs.firstOrNull()?.note.orEmpty(),
                        existingLogIdsByTag = logs.associate { it.tag to it.id },
                    )
                }
            }
        }
    }
}
