package com.mrperfectlyfine.petu.feature.period.ui.settings

import android.os.Looper
import androidx.lifecycle.ViewModelStore
import com.mrperfectlyfine.petu.core.common.LocalDateSource
import com.mrperfectlyfine.petu.core.common.LocalDay
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import com.mrperfectlyfine.petu.feature.period.data.model.CycleEntry
import com.mrperfectlyfine.petu.feature.period.domain.repository.PeriodRepository
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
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
import org.mockito.kotlin.verify
import org.mockito.kotlin.times
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class PeriodSettingsViewModelTest {
    private val repository = mock<PeriodRepository>()
    private val cycleOverride = MutableStateFlow<Int?>(null)
    private val periodOverride = MutableStateFlow<Int?>(null)
    private val store = ViewModelStore()
    private val entries = MutableStateFlow(emptyList<CycleEntry>())
    private val days = MutableStateFlow(LocalDay(LocalDate.of(2025, 12, 31), ZoneId.of("UTC")))
    private val localDateSource = mock<LocalDateSource>().also { whenever(it.current).thenReturn(days) }

    private fun model(): PeriodSettingsViewModel {
        whenever(repository.getAllCycleEntries()).thenReturn(entries)
        whenever(repository.averageCycleLengthOverrideDays).thenReturn(cycleOverride)
        whenever(repository.averagePeriodLengthOverrideDays).thenReturn(periodOverride)
        return PeriodSettingsViewModel(repository, ActionFeedback(), localDateSource).also {
            store.put("settings", it)
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @After
    fun close() = store.clear()

    @Test
    fun `no history displays effective defaults without persisting an override`() = runBlocking {
        val viewModel = model()
        assertTrue(viewModel.state.value.isLoaded)
        assertEquals("28", viewModel.state.value.cycleLengthSavedText)
        assertEquals("5", viewModel.state.value.periodLengthSavedText)
        assertFalse(viewModel.state.value.canSaveCycleLength)
        assertFalse(viewModel.state.value.canSavePeriodLength)
        verify(repository, never()).setAverageCycleLengthOverrideDays(any())
        verify(repository, never()).setAveragePeriodLengthOverrideDays(any())
    }

    @Test
    fun `modal close signal follows successful persistence and identifies the edited length`() = runBlocking {
        whenever(repository.setAverageCycleLengthOverrideDays(30)).thenThrow(IllegalStateException("disk unavailable"))
        val viewModel = model()
        val signals = mutableListOf<PeriodLengthSaved>()
        val collector = launch(start = CoroutineStart.UNDISPATCHED) { viewModel.effects.collect { signals += it } }
        try {
            viewModel.onCycleLengthTextChanged("30")
            viewModel.onSaveCycleLength()
            shadowOf(Looper.getMainLooper()).idle()
            yield()
            assertTrue(signals.isEmpty())
            assertNotNull(viewModel.state.value.cycleLengthError)

            viewModel.onPeriodLengthTextChanged("7")
            viewModel.onSavePeriodLength()
            shadowOf(Looper.getMainLooper()).idle()
            yield()
            verify(repository).setAveragePeriodLengthOverrideDays(7)
            assertEquals(listOf(PeriodLengthSaved(isCycle = false)), signals)
            assertEquals("7", viewModel.state.value.periodLengthSavedText)
            assertFalse(viewModel.state.value.canSavePeriodLength)
            assertEquals("30", viewModel.state.value.cycleLengthText)
        } finally {
            collector.cancel()
        }
    }

    @Test
    fun `saving one override retains the other fields unsaved draft`() = runBlocking {
        val viewModel = model()
        viewModel.onPeriodLengthTextChanged("7")
        viewModel.onCycleLengthTextChanged("30")
        viewModel.onSaveCycleLength()
        shadowOf(Looper.getMainLooper()).idle()
        verify(repository).setAverageCycleLengthOverrideDays(30)
        cycleOverride.value = 30
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals("7", viewModel.state.value.periodLengthText)
        assertTrue(viewModel.state.value.canSavePeriodLength)
        assertFalse(viewModel.state.value.canSaveCycleLength)

        viewModel.onCycleLengthTextChanged("32")
        periodOverride.value = 7
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("32", viewModel.state.value.cycleLengthText)
        assertTrue(viewModel.state.value.canSaveCycleLength)
        assertFalse(viewModel.state.value.canSavePeriodLength)
    }

    @Test
    fun `zero negative empty and overflowing lengths never write`() = runBlocking {
        val viewModel = model()
        listOf("0", "-1", "", "2147483648").forEach { invalid ->
            viewModel.onCycleLengthTextChanged(invalid)
            viewModel.onPeriodLengthTextChanged(invalid)
            assertFalse(viewModel.state.value.canSaveCycleLength)
            assertFalse(viewModel.state.value.canSavePeriodLength)
            viewModel.onSaveCycleLength()
            viewModel.onSavePeriodLength()
        }
        shadowOf(Looper.getMainLooper()).idle()
        verify(repository, never()).setAverageCycleLengthOverrideDays(any())
        verify(repository, never()).setAveragePeriodLengthOverrideDays(any())
        viewModel.onPeriodLengthTextChanged("0")
        assertNotNull(viewModel.state.value.periodLengthError)
    }

    @Test
    fun `failed override save retains the input and waits for explicit Save`() = runBlocking {
        whenever(repository.setAverageCycleLengthOverrideDays(30)).thenThrow(IllegalStateException("disk unavailable"))
        val viewModel = model()
        viewModel.onCycleLengthTextChanged("30")
        viewModel.onSaveCycleLength()
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("30", viewModel.state.value.cycleLengthText)
        assertNotNull(viewModel.state.value.cycleLengthError)
        assertTrue(viewModel.state.value.canSaveCycleLength)

        periodOverride.value = 7
        shadowOf(Looper.getMainLooper()).idle()
        verify(repository, times(1)).setAverageCycleLengthOverrideDays(30)
        viewModel.onSaveCycleLength()
        shadowOf(Looper.getMainLooper()).idle()
        verify(repository, times(2)).setAverageCycleLengthOverrideDays(30)
    }

    @Test
    fun `local day refreshes computed hints without replacing either unsaved settings field`() = runBlocking {
        val december = LocalDate.of(2025, 12, 30)
        val january = LocalDate.of(2026, 1, 1)
        entries.value = listOf(
            CycleEntry(1, december, december.plusDays(1)),
            CycleEntry(2, january, january.plusDays(5)),
        )
        val viewModel = model()
        assertEquals(2, viewModel.state.value.computedPeriodLengthDays)
        viewModel.onCycleLengthTextChanged("35")
        viewModel.onPeriodLengthTextChanged("9")

        days.value = LocalDay(january, ZoneId.of("UTC"))
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(2, viewModel.state.value.computedCycleLengthDays)
        assertEquals(4, viewModel.state.value.computedPeriodLengthDays)
        assertEquals("35", viewModel.state.value.cycleLengthText)
        assertEquals("9", viewModel.state.value.periodLengthText)
        assertEquals("2", viewModel.state.value.cycleLengthSavedText)
        assertEquals("4", viewModel.state.value.periodLengthSavedText)
        verify(repository, never()).setAverageCycleLengthOverrideDays(any())
        verify(repository, never()).setAveragePeriodLengthOverrideDays(any())
    }
}
