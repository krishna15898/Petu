package com.example.petu.feature.period.ui.history

import android.os.Looper
import androidx.lifecycle.ViewModelStore
import com.example.petu.core.ui.feedback.ActionFeedback
import com.example.petu.feature.period.data.model.CycleEntry
import com.example.petu.feature.period.domain.model.CycleStats
import com.example.petu.feature.period.domain.repository.DuplicateCycleStartException
import com.example.petu.feature.period.domain.repository.PeriodRepository
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.any
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.whenever
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class PeriodHistoryViewModelTest {
    private val store = ViewModelStore()

    @After
    fun close() = store.clear()

    @Test
    fun `duplicate rejection exposes an editable error without leaving Save busy`() = runBlocking {
        val repository = mock<PeriodRepository>()
        whenever(repository.getAllCycleEntries()).thenReturn(flowOf(emptyList<CycleEntry>()))
        whenever(repository.getCycleStats(any())).thenReturn(flowOf(CycleStats()))
        whenever(repository.upsertCycleEntry(any())).thenThrow(DuplicateCycleStartException())
        val viewModel = PeriodHistoryViewModel(repository, ActionFeedback())
        store.put("history", viewModel)
        shadowOf(Looper.getMainLooper()).idle()
        val date = LocalDate.of(2026, 10, 9)
        viewModel.onSaveCycle(null, date, date.plusDays(4))
        shadowOf(Looper.getMainLooper()).idle()

        verify(repository).upsertCycleEntry(any())
        assertFalse(viewModel.state.value.isSavingCycle)
        assertNotNull(viewModel.state.value.cycleSaveError)
        viewModel.onCycleEditorOpened()
        org.junit.Assert.assertNull(viewModel.state.value.cycleSaveError)
    }
}
