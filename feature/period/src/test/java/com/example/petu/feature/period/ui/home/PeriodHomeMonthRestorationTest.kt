package com.example.petu.feature.period.ui.home

import android.os.Looper
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import com.example.petu.core.ui.feedback.ActionFeedback
import com.example.petu.feature.period.data.model.CycleEntry
import com.example.petu.feature.period.data.model.SymptomLog
import com.example.petu.feature.period.data.model.SymptomTag
import com.example.petu.feature.period.domain.model.CycleStats
import com.example.petu.feature.period.domain.repository.PeriodRepository
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class PeriodHomeMonthRestorationTest {
    private val store = ViewModelStore()
    private val december = LocalDate.of(2025, 12, 15)
    private val january = LocalDate.of(2026, 1, 4)
    private val rows = listOf(
        CycleEntry(1, december, december.plusDays(1)),
        CycleEntry(2, january, january.plusDays(1)),
    )

    @After
    fun close() = store.clear()

    private fun repository(entries: Flow<List<CycleEntry>>): PeriodRepository = mock<PeriodRepository>().also {
        whenever(it.getAllCycleEntries()).thenReturn(entries)
        whenever(it.getCycleStats(any())).thenReturn(flowOf(CycleStats(averagePeriodLengthDays = 7)))
        whenever(it.getCycleProjections(any())).thenReturn(flowOf(emptyList()))
        whenever(it.getRetrospectiveOvulations()).thenReturn(flowOf(emptyList()))
        whenever(it.getAllSymptomLogs()).thenReturn(flowOf(listOf(
            SymptomLog(10, december.plusDays(2), SymptomTag.FATIGUE, "Saved December note"),
            SymptomLog(11, january.plusDays(2), SymptomTag.HEADACHE, "Saved January note"),
        )))
    }

    private fun model(repository: PeriodRepository, handle: SavedStateHandle): PeriodHomeViewModel =
        PeriodHomeViewModel(repository, ActionFeedback(), handle).also {
            store.put("period", it)
            shadowOf(Looper.getMainLooper()).idle()
        }

    private fun recreatedHandle(handle: SavedStateHandle) =
        SavedStateHandle(handle.keys().associateWith { handle.get<Any>(it) })

    @Test
    fun `month paging across year boundary survives process recreation with correct calendar rows`() {
        val repository = repository(flowOf(rows))
        val handle = SavedStateHandle(mapOf("period.browsedMonth" to "2026-01"))
        val original = model(repository, handle)
        original.onPreviousMonth()
        assertEquals("2025-12", handle.get<String>("period.browsedMonth"))
        val saved = recreatedHandle(handle)
        store.clear()

        val restored = model(repository, saved)
        assertEquals(YearMonth.of(2025, 12), restored.state.value.month)
        assertEquals(setOf(december, december.plusDays(1)), restored.state.value.periodDatesInMonth)
        assertEquals(setOf(december.plusDays(2)), restored.state.value.symptomDatesInMonth)
        assertEquals(rows, restored.state.value.entries)

        restored.onNextMonth()
        assertEquals(YearMonth.of(2026, 1), restored.state.value.month)
        assertEquals("2026-01", saved.get<String>("period.browsedMonth"))
        assertEquals(setOf(january, january.plusDays(1)), restored.state.value.periodDatesInMonth)
        assertEquals(setOf(january.plusDays(2)), restored.state.value.symptomDatesInMonth)
    }

    @Test
    fun `paging while stored data is loading preserves restored month without marking editor ready`() {
        val delayed = MutableSharedFlow<List<CycleEntry>>(replay = 1)
        val repository = repository(delayed)
        val handle = SavedStateHandle(mapOf("period.browsedMonth" to "2026-01"))
        val original = model(repository, handle)
        assertFalse(original.state.value.isLoaded)
        original.onPreviousMonth()
        assertFalse(original.state.value.isLoaded)
        val saved = recreatedHandle(handle)
        store.clear()

        val restored = model(repository, saved)
        assertEquals(YearMonth.of(2025, 12), restored.state.value.month)
        assertFalse(restored.state.value.isLoaded)
        assertTrue(delayed.tryEmit(rows))
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue(restored.state.value.isLoaded)
        assertEquals(YearMonth.of(2025, 12), restored.state.value.month)
        assertEquals(setOf(december, december.plusDays(1)), restored.state.value.periodDatesInMonth)
        assertEquals(7, restored.state.value.stats.averagePeriodLengthDays)
    }
}
