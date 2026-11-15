package com.mrperfectlyfine.petu.feature.period.ui.symptom

import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import com.mrperfectlyfine.petu.core.backup.BackupStateGate
import com.mrperfectlyfine.petu.core.backup.BackupRecoveryRequiredException
import com.mrperfectlyfine.petu.core.backup.BackupStaleCommandException
import com.mrperfectlyfine.petu.core.common.LocalDateSource
import com.mrperfectlyfine.petu.core.common.LocalDay
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import com.mrperfectlyfine.petu.feature.period.data.model.SymptomLog
import com.mrperfectlyfine.petu.feature.period.data.model.SymptomTag
import com.mrperfectlyfine.petu.feature.period.domain.repository.PeriodRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class SymptomLogViewModelTest {
    private val date = LocalDate.of(2026, 10, 6)
    private val existing = listOf(SymptomLog(id = 7, date = date, tag = SymptomTag.FATIGUE, note = "Saved note"))
    private val persisted = MutableStateFlow(existing)
    private val repository = mock<PeriodRepository>()
    private val store = ViewModelStore()
    private val days = MutableStateFlow(LocalDay(LocalDate.of(2026, 10, 9), ZoneId.of("UTC")))
    private val localDateSource = mock<LocalDateSource>().also { whenever(it.current).thenReturn(days) }
    private lateinit var lastHandle: SavedStateHandle

    private fun model(openEditor: Boolean = true, restoredEditorOpen: Boolean? = null, stability: BackupStateGate? = null, persistence: PeriodRepository = repository, calendarEntry: Boolean = false): SymptomLogViewModel {
        whenever(repository.getSymptomLogsForDate(date)).thenReturn(persisted)
        whenever(repository.getAllSymptomLogs()).thenReturn(persisted)
        val handle = SavedStateHandle(
            (if (calendarEntry) emptyMap() else mapOf("dateEpochDay" to date.toEpochDay(), "openEditor" to openEditor)) +
                (restoredEditorOpen?.let { mapOf("symptom.editorOpen" to it) } ?: emptyMap()),
        )
        if (calendarEntry) whenever(repository.getSymptomLogsForDate(days.value.date)).thenReturn(MutableStateFlow(emptyList()))
        lastHandle = handle
        return SymptomLogViewModel(persistence, handle, ActionFeedback(), localDateSource, stability).also {
            store.put("symptom", it)
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @After
    fun close() {
        store.clear()
    }

    @Test
    fun `calendar logging navigates only after persistence succeeds not cancel or failed Save`() = runBlocking {
        val viewModel = model(openEditor = false, calendarEntry = true)
        assertFalse(viewModel.state.value.editorOpen)
        assertEquals(days.value.date, viewModel.state.value.date)
        val effects = mutableListOf<SymptomLogEffect>()
        val observer = launch(kotlinx.coroutines.Dispatchers.Unconfined) {
            viewModel.effects.collect { effects += it }
        }
        try {
            viewModel.onOpenEditor(date)
            shadowOf(Looper.getMainLooper()).idle()
            viewModel.onNoteChanged("Synthetic draft")
            viewModel.onEditorDismissed()
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue(effects.isEmpty())
            verify(repository, never()).saveSymptomLogsForDate(any(), any(), any())

            viewModel.onOpenEditor(date)
            shadowOf(Looper.getMainLooper()).idle()
            whenever(repository.saveSymptomLogsForDate(any(), any(), any()))
                .thenThrow(IllegalStateException("Synthetic save failure")).thenReturn(Unit)
            viewModel.onSave()
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue(viewModel.state.value.editorOpen)
            assertNotNull(viewModel.state.value.saveError)
            assertTrue(effects.isEmpty())
            viewModel.onSave()
            shadowOf(Looper.getMainLooper()).idle()
            assertFalse(viewModel.state.value.editorOpen)
            assertEquals(listOf(SymptomLogEffect.Saved(date)), effects)
            verify(repository, times(2)).saveSymptomLogsForDate(any(), any(), any())
        } finally { observer.cancel() }
    }

    @Test
    fun `day moving before an open draft blocks Save without losing input or writing`() = runBlocking {
        val viewModel = model()
        viewModel.onNoteChanged("Retained date-change draft")
        days.value = LocalDay(date.minusDays(1), ZoneId.of("UTC"))
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse(viewModel.state.value.canSave)
        viewModel.onSave()
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(viewModel.state.value.editorOpen)
        assertEquals(date, viewModel.state.value.date)
        assertEquals("Retained date-change draft", viewModel.state.value.note)
        assertEquals(setOf(SymptomTag.FATIGUE), viewModel.state.value.selectedTags)
        assertEquals("Symptoms can be logged for today or earlier.", viewModel.state.value.saveError)
        verify(repository, never()).saveSymptomLogsForDate(any(), any(), any())
    }

    @Test
    fun `blocked recovery command retains symptom draft without launching persistence`() = runBlocking {
        val gate = mock<BackupStateGate>()
        whenever(gate.captureCommandGeneration()).thenThrow(BackupRecoveryRequiredException("Finish restore recovery first."))
        val viewModel = model(stability = gate)
        viewModel.onNoteChanged("Unsaved recovery draft")
        viewModel.onSave()
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(viewModel.state.value.editorOpen)
        assertEquals("Unsaved recovery draft", viewModel.state.value.note)
        assertEquals("Finish restore recovery first.", viewModel.state.value.saveError)
        assertFalse(viewModel.state.value.isSaving)
        verify(repository, never()).saveSymptomLogsForDate(any(), any(), any())
    }

    @Test
    fun `queued stale save keeps draft clears busy and never mutates restored data`() = runBlocking {
        val gate = mock<BackupStateGate>()
        whenever(gate.captureCommandGeneration()).thenReturn(7L)
        whenever(gate.withStableState<Unit>(any(), any())).thenThrow(BackupStaleCommandException())
        val viewModel = model(stability = gate)
        viewModel.onNoteChanged("Pre-import draft")
        viewModel.onSave()
        shadowOf(Looper.getMainLooper()).idle()
        assertTrue(viewModel.state.value.editorOpen)
        assertEquals("Pre-import draft", viewModel.state.value.note)
        assertFalse(viewModel.state.value.isSaving)
        assertNotNull(viewModel.state.value.saveError)
        verify(repository, never()).saveSymptomLogsForDate(any(), any(), any())
    }

    @Test
    fun `history delete failure retains day and pauses until another explicit delete`() = runBlocking {
        val releaseFailure = CompletableDeferred<Unit>()
        var attempts = 0
        val failing = object : PeriodRepository by repository {
            override suspend fun saveSymptomLogsForDate(date: LocalDate, tags: Set<SymptomTag>, note: String?) {
                assertEquals(this@SymptomLogViewModelTest.date, date)
                assertTrue(tags.isEmpty())
                org.junit.Assert.assertNull(note)
                attempts++
                releaseFailure.await()
                throw IllegalStateException("Synthetic storage failure")
            }
        }
        val viewModel = model(openEditor = false, persistence = failing)
        viewModel.onHistoryDayDeleted(date)
        viewModel.onHistoryDayDeleted(date)
        assertTrue(date in viewModel.state.value.deletingDates)
        releaseFailure.complete(Unit)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(existing, viewModel.state.value.history)
        assertTrue(viewModel.state.value.deletingDates.isEmpty())
        assertNotNull(viewModel.state.value.historyDeleteError)
        assertEquals(1, attempts)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(1, attempts)
        viewModel.onHistoryDayDeleted(date)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(2, attempts)
    }

    @Test
    fun `dropdown and note edits never persist before Save`() = runBlocking {
        val viewModel = model()
        viewModel.onNoteChanged("Unsaved note")
        viewModel.onTagToggled(SymptomTag.HEADACHE)
        viewModel.onTagToggled(SymptomTag.CRAMPS)
        viewModel.onTagToggled(SymptomTag.FATIGUE)

        assertEquals(setOf(SymptomTag.HEADACHE, SymptomTag.CRAMPS), viewModel.state.value.selectedTags)
        assertEquals("Unsaved note", viewModel.state.value.note)
        assertEquals(existing, viewModel.state.value.history)
        verify(repository, never()).saveSymptomLogsForDate(any(), any(), any())
        verify(repository, never()).upsertSymptomLog(any())
        verify(repository, never()).deleteSymptomLog(any())
    }

    @Test
    fun `Save submits all selected symptoms and trimmed note once then closes`() = runBlocking {
        val viewModel = model()
        viewModel.onNoteChanged("  A new note  ")
        viewModel.onTagToggled(SymptomTag.HEADACHE)
        viewModel.onTagToggled(SymptomTag.FATIGUE)
        viewModel.onSave()
        viewModel.onSave()
        shadowOf(Looper.getMainLooper()).idle()

        verify(repository, times(1)).saveSymptomLogsForDate(date, setOf(SymptomTag.HEADACHE), "A new note")
        assertFalse(viewModel.state.value.editorOpen)
        assertFalse(viewModel.state.value.isSaving)
    }

    @Test
    fun `dismiss discards tags and note and reopening restores saved values`() = runBlocking {
        val viewModel = model()
        viewModel.onNoteChanged("Unsaved note")
        viewModel.onTagToggled(SymptomTag.HEADACHE)
        viewModel.onEditorDismissed()
        viewModel.onOpenEditor(date)
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(setOf(SymptomTag.FATIGUE), viewModel.state.value.selectedTags)
        assertEquals("Saved note", viewModel.state.value.note)
        verify(repository, never()).saveSymptomLogsForDate(any(), any(), any())
    }

    @Test
    fun `live database emissions leave the open draft intact`() {
        val viewModel = model()
        viewModel.onNoteChanged("Unsaved note")
        viewModel.onTagToggled(SymptomTag.HEADACHE)
        viewModel.onTagToggled(SymptomTag.FATIGUE)
        persisted.value = existing + SymptomLog(id = 8, date = date, tag = SymptomTag.BLOATING, note = "Other saved note")
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(setOf(SymptomTag.HEADACHE), viewModel.state.value.selectedTags)
        assertEquals("Unsaved note", viewModel.state.value.note)
        assertEquals(persisted.value, viewModel.state.value.history)
    }

    @Test
    fun `switching date discards the old draft and Save cannot leak it into another day`() = runBlocking {
        val otherDate = date.minusDays(1)
        whenever(repository.getSymptomLogsForDate(otherDate)).thenReturn(flowOf(emptyList()))
        val viewModel = model()
        viewModel.onNoteChanged("Unsaved note")
        viewModel.onTagToggled(SymptomTag.HEADACHE)
        viewModel.onDateSelected(otherDate)
        shadowOf(Looper.getMainLooper()).idle()
        viewModel.onSave()

        assertEquals(otherDate, viewModel.state.value.date)
        assertTrue(viewModel.state.value.selectedTags.isEmpty())
        assertEquals("", viewModel.state.value.note)
        assertFalse(viewModel.state.value.canSave)
        verify(repository, never()).saveSymptomLogsForDate(any(), any(), any())
    }

    @Test
    fun `calendar route opens editor for selected date while history route stays closed`() {
        val fromCalendar = model(openEditor = true)
        assertEquals(date, fromCalendar.state.value.date)
        assertTrue(fromCalendar.state.value.editorOpen)
        assertEquals(setOf(SymptomTag.FATIGUE), fromCalendar.state.value.selectedTags)

        val historyOnly = model(openEditor = false)
        assertFalse(historyOnly.state.value.editorOpen)
        assertEquals(existing, historyOnly.state.value.history)
    }

    @Test
    fun `dismissed calendar editor does not reopen after saved-state recreation`() {
        assertFalse(model(openEditor = true, restoredEditorOpen = false).state.value.editorOpen)
    }

    @Test
    fun `process recreation retains unsaved tags and note while Cancel clears the restored draft`() {
        val original = model()
        original.onTagToggled(SymptomTag.HEADACHE)
        original.onNoteChanged("Unsaved draft note")
        val restoredHandle = SavedStateHandle(lastHandle.keys().associateWith { lastHandle.get<Any>(it) })
        val restored = SymptomLogViewModel(repository, restoredHandle, ActionFeedback(), localDateSource)
        store.put("symptom", restored)
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue(restored.state.value.editorOpen)
        assertEquals(setOf(SymptomTag.FATIGUE, SymptomTag.HEADACHE), restored.state.value.selectedTags)
        assertEquals("Unsaved draft note", restored.state.value.note)
        assertEquals(setOf(SymptomTag.FATIGUE), restored.state.value.savedTags)
        restored.onEditorDismissed()
        assertFalse(restoredHandle.contains("symptom.draftTags"))
        restored.onOpenEditor(date)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("Saved note", restored.state.value.note)
    }

    @Test
    fun `local day changes keep the absolute symptom editor date tags and note draft`() {
        val retained = model()
        retained.onTagToggled(SymptomTag.HEADACHE)
        retained.onNoteChanged("Unsaved midnight draft")
        val savedDraft = lastHandle.keys().associateWith { lastHandle.get<Any>(it) }

        days.value = LocalDay(LocalDate.of(2026, 10, 10), ZoneId.of("Pacific/Auckland"))
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(days.value, retained.localDay.value)
        assertEquals(date, retained.state.value.date)
        assertTrue(retained.state.value.editorOpen)
        assertEquals(setOf(SymptomTag.FATIGUE, SymptomTag.HEADACHE), retained.state.value.selectedTags)
        assertEquals("Unsaved midnight draft", retained.state.value.note)
        assertEquals(savedDraft, lastHandle.keys().associateWith { lastHandle.get<Any>(it) })
    }

    @Test
    fun `failed Save retains editable draft for retry`() = runBlocking {
        whenever(repository.saveSymptomLogsForDate(date, setOf(SymptomTag.FATIGUE), "New note"))
            .thenThrow(IllegalStateException("disk unavailable"))
        val viewModel = model()
        viewModel.onNoteChanged("New note")
        viewModel.onSave()
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue(viewModel.state.value.editorOpen)
        assertEquals(setOf(SymptomTag.FATIGUE), viewModel.state.value.selectedTags)
        assertEquals("New note", viewModel.state.value.note)
        assertNotNull(viewModel.state.value.saveError)
        assertTrue(viewModel.state.value.canSave)
    }
}
