package com.example.petu.feature.period.ui.settings

import android.os.Looper
import androidx.lifecycle.ViewModelStore
import com.example.petu.core.ui.feedback.ActionFeedback
import com.example.petu.feature.period.data.model.CycleEntry
import com.example.petu.feature.period.domain.repository.PeriodRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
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

    private fun model(): PeriodSettingsViewModel {
        whenever(repository.getAllCycleEntries()).thenReturn(MutableStateFlow(emptyList<CycleEntry>()))
        whenever(repository.averageCycleLengthOverrideDays).thenReturn(cycleOverride)
        whenever(repository.averagePeriodLengthOverrideDays).thenReturn(periodOverride)
        return PeriodSettingsViewModel(repository, ActionFeedback()).also {
            store.put("settings", it)
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    @After
    fun close() = store.clear()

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
}
