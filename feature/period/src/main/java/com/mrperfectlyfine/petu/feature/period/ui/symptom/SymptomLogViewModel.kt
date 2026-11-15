package com.mrperfectlyfine.petu.feature.period.ui.symptom

import androidx.lifecycle.SavedStateHandle
import com.mrperfectlyfine.petu.core.backup.BackupStateException
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.common.LocalDateSource
import com.mrperfectlyfine.petu.feature.period.ui.PeriodCommandToken
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import com.mrperfectlyfine.petu.core.ui.mvi.PetuViewModel
import com.mrperfectlyfine.petu.feature.period.data.model.SymptomLog
import com.mrperfectlyfine.petu.feature.period.data.model.SymptomTag
import com.mrperfectlyfine.petu.feature.period.domain.repository.PeriodRepository
import com.mrperfectlyfine.petu.feature.period.ui.navigation.PeriodSymptomLogRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class SymptomLogUiState(
    val date: LocalDate = LocalDate.now(),
    val today: LocalDate = LocalDate.now(),
    val editorOpen: Boolean = false,
    /** The entire editor is a draft: neither selection nor note writes until Save. */
    val selectedTags: Set<SymptomTag> = emptySet(),
    val note: String = "",
    val savedTags: Set<SymptomTag> = emptySet(),
    val editorLoaded: Boolean = false,
    val isSaving: Boolean = false,
    val saveError: String? = null,
    val history: List<SymptomLog> = emptyList(),
    val deletingDates: Set<LocalDate> = emptySet(),
    val historyDeleteError: String? = null,
) {
    val canSave: Boolean
        get() = editorOpen && editorLoaded && !isSaving && !date.isAfter(today) &&
            (selectedTags.isNotEmpty() || savedTags.isNotEmpty())
}

sealed interface SymptomLogEffect {
    data class Saved(val date: LocalDate) : SymptomLogEffect
}

@HiltViewModel
class SymptomLogViewModel @Inject constructor(
    private val repository: PeriodRepository,
    private val savedStateHandle: SavedStateHandle,
    private val feedback: ActionFeedback,
    private val localDateSource: LocalDateSource,
    private val stability: BackupStateGate? = null,
) : PetuViewModel<SymptomLogUiState, SymptomLogEffect>(SymptomLogUiState(date = localDateSource.current.value.date, today = localDateSource.current.value.date)) {

    val localDay = localDateSource.current

    private var loadJob: Job? = null
    private var restoredDraft: Pair<Set<SymptomTag>, String>? = null

    init {
        val route = savedStateHandle.toRoute<PeriodSymptomLogRoute>()
        val date = route.initialDate(savedStateHandle[SELECTED_DATE_KEY], localDay.value.date)
        val editorOpen = savedStateHandle.get<Boolean>(EDITOR_OPEN_KEY) ?: route.openEditor
        if (editorOpen && savedStateHandle.get<Long>(DRAFT_DATE_KEY) == date.toEpochDay()) {
            val restoredNames = savedStateHandle.get<ArrayList<String>>(DRAFT_TAGS_KEY).orEmpty()
            restoredDraft = SymptomTag.entries.filter { it.name in restoredNames }.toSet() to
                savedStateHandle.get<String>(DRAFT_NOTE_KEY).orEmpty()
        }
        setState { copy(date = date, editorOpen = editorOpen) }
        loadForDate(date)
        viewModelScope.launch {
            localDay.collect { day -> setState { copy(today = day.date) } }
        }
        viewModelScope.launch {
            repository.getAllSymptomLogs().collect { logs -> setState { copy(history = logs) } }
        }
    }

    fun onOpenEditor(date: LocalDate = localDay.value.date) {
        if (state.value.isSaving) return
        savedStateHandle[EDITOR_OPEN_KEY] = true
        setState { copy(editorOpen = true) }
        onDateSelected(date)
    }

    fun onEditorDismissed() {
        if (state.value.isSaving) return
        savedStateHandle[EDITOR_OPEN_KEY] = false
        clearDraft()
        setState {
            copy(editorOpen = false, selectedTags = emptySet(), note = "", editorLoaded = false, saveError = null)
        }
    }

    fun onDateSelected(date: LocalDate) {
        if (state.value.isSaving) return
        savedStateHandle[SELECTED_DATE_KEY] = date.toEpochDay()
        clearDraft()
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

    fun onNoteChanged(note: String) {
        setState {
            if (!editorOpen || !editorLoaded || isSaving) this else copy(note = note, saveError = null)
        }
        retainDraft()
    }

    fun onTagToggled(tag: SymptomTag) {
        setState {
            if (!editorOpen || !editorLoaded || isSaving) this else copy(
                selectedTags = if (tag in selectedTags) selectedTags - tag else selectedTags + tag,
                saveError = null,
            )
        }
        retainDraft()
    }

    fun onSave() {
        val draft = state.value
        if (draft.date.isAfter(localDay.value.date)) {
            setState { copy(saveError = "Symptoms can be logged for today or earlier.") }
            return
        }
        if (!draft.canSave) return
        val command = try { PeriodCommandToken.capture(stability) }
            catch (e: BackupStateException) { setState { copy(saveError = e.message) }; return }
        // Guard immediately, so rapid Save taps cannot submit the same draft twice.
        setState { copy(isSaving = true, saveError = null) }
        viewModelScope.launch {
            try {
                command.run { repository.saveSymptomLogsForDate(draft.date, draft.selectedTags, draft.note.trim().ifEmpty { null }) }
                savedStateHandle[EDITOR_OPEN_KEY] = false
                clearDraft()
                setState {
                    copy(editorOpen = false, selectedTags = emptySet(), note = "", editorLoaded = false, isSaving = false)
                }
                sendEffect(SymptomLogEffect.Saved(draft.date))
                feedback.show("Symptoms saved")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: BackupStateException) {
                setState { copy(isSaving = false, saveError = e.message) }
            } catch (_: Exception) {
                setState { copy(isSaving = false, saveError = "Couldn't save symptoms. Please try again.") }
            }
        }
    }

    fun onHistoryDayDeleted(date: LocalDate) {
        if (date in state.value.deletingDates) return
        val command = try { PeriodCommandToken.capture(stability) }
            catch (e: BackupStateException) { setState { copy(historyDeleteError = e.message) }; return }
        setState { copy(deletingDates = deletingDates + date, historyDeleteError = null) }
        viewModelScope.launch {
            try {
                command.run { repository.saveSymptomLogsForDate(date, emptySet(), null) }
                feedback.show("Logged symptoms deleted")
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (e: BackupStateException) { setState { copy(historyDeleteError = e.message) } }
            catch (_: Exception) { setState { copy(historyDeleteError = "Couldn't delete symptoms. Please try again.") } }
            finally { setState { copy(deletingDates = deletingDates - date) } }
        }
    }

    private fun loadForDate(date: LocalDate) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            repository.getSymptomLogsForDate(date).collect { logs ->
                val tags = logs.map { it.tag }.toSet()
                val persistedNote = logs.firstOrNull { !it.note.isNullOrBlank() }?.note.orEmpty()
                val draft = restoredDraft
                setState {
                    if (this.date != date) this else copy(
                        // Live history/backup emissions cannot overwrite unsaved edits.
                        selectedTags = if (editorLoaded) selectedTags else draft?.first ?: tags,
                        note = if (editorLoaded) note else draft?.second ?: persistedNote,
                        savedTags = tags,
                        editorLoaded = true,
                    )
                }
                restoredDraft = null
            }
        }
    }

    private fun retainDraft() {
        val draft = state.value
        if (!draft.editorOpen || !draft.editorLoaded || draft.isSaving) return
        savedStateHandle[DRAFT_DATE_KEY] = draft.date.toEpochDay()
        savedStateHandle[DRAFT_TAGS_KEY] = ArrayList(draft.selectedTags.map { it.name })
        savedStateHandle[DRAFT_NOTE_KEY] = draft.note
    }

    private fun clearDraft() {
        restoredDraft = null
        savedStateHandle.remove<Long>(DRAFT_DATE_KEY)
        savedStateHandle.remove<ArrayList<String>>(DRAFT_TAGS_KEY)
        savedStateHandle.remove<String>(DRAFT_NOTE_KEY)
    }

    private companion object {
        const val SELECTED_DATE_KEY = "symptom.selectedDateEpochDay"
        const val EDITOR_OPEN_KEY = "symptom.editorOpen"
        const val DRAFT_DATE_KEY = "symptom.draftDateEpochDay"
        const val DRAFT_TAGS_KEY = "symptom.draftTags"
        const val DRAFT_NOTE_KEY = "symptom.draftNote"
    }
}
