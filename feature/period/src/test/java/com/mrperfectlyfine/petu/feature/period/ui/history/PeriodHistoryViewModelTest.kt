package com.mrperfectlyfine.petu.feature.period.ui.history

import android.os.Looper
import androidx.lifecycle.ViewModelStore
import com.mrperfectlyfine.petu.core.common.LocalDateSource
import com.mrperfectlyfine.petu.core.common.LocalDay
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import com.mrperfectlyfine.petu.feature.period.data.model.CycleEntry
import com.mrperfectlyfine.petu.feature.period.domain.model.CycleStats
import com.mrperfectlyfine.petu.feature.period.domain.repository.DuplicateCycleStartException
import com.mrperfectlyfine.petu.feature.period.domain.repository.PeriodRepository
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.CompletableDeferred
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
import java.time.ZoneId

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE)
class PeriodHistoryViewModelTest {
    private val store = ViewModelStore()
    private val localDateSource = mock<LocalDateSource>().also {
        whenever(it.current).thenReturn(MutableStateFlow(LocalDay(LocalDate.of(2026, 10, 9), ZoneId.of("UTC"))))
    }

    @After
    fun close() = store.clear()

    @Test
    fun `duplicate rejection exposes an editable error without leaving Save busy`() = runBlocking {
        val repository = mock<PeriodRepository>()
        whenever(repository.getAllCycleEntries()).thenReturn(flowOf(emptyList<CycleEntry>()))
        whenever(repository.getCycleStats(any())).thenReturn(flowOf(CycleStats()))
        whenever(repository.upsertCycleEntry(any())).thenThrow(DuplicateCycleStartException())
        val viewModel = PeriodHistoryViewModel(repository, ActionFeedback(), localDateSource)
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

    @Test
    fun `failed delete retains row clears busy and requires another explicit delete`() = runBlocking {
        val entry = CycleEntry(id = 7, startDate = LocalDate.of(2026, 9, 1))
        val backing = mock<PeriodRepository>()
        whenever(backing.getAllCycleEntries()).thenReturn(flowOf(listOf(entry)))
        whenever(backing.getCycleStats(any())).thenReturn(flowOf(CycleStats()))
        val releaseFailure = CompletableDeferred<Unit>()
        var attempts = 0
        val repository = object : PeriodRepository by backing {
            override suspend fun deleteCycleEntry(id: Long) {
                org.junit.Assert.assertEquals(7L, id)
                attempts++
                releaseFailure.await()
                throw IllegalStateException("Synthetic storage failure")
            }
        }
        val viewModel = PeriodHistoryViewModel(repository, ActionFeedback(), localDateSource)
        store.put("history", viewModel)
        shadowOf(Looper.getMainLooper()).idle()
        viewModel.onDelete(7)
        viewModel.onDelete(7)
        org.junit.Assert.assertTrue(7L in viewModel.state.value.deletingCycleIds)
        releaseFailure.complete(Unit)
        shadowOf(Looper.getMainLooper()).idle()
        org.junit.Assert.assertEquals(1, attempts)
        org.junit.Assert.assertEquals(listOf(entry), viewModel.state.value.entries)
        org.junit.Assert.assertTrue(viewModel.state.value.deletingCycleIds.isEmpty())
        assertNotNull(viewModel.state.value.deleteError)
        shadowOf(Looper.getMainLooper()).idle()
        org.junit.Assert.assertEquals(1, attempts)
        viewModel.onDelete(7)
        shadowOf(Looper.getMainLooper()).idle()
        org.junit.Assert.assertEquals(2, attempts)
    }
}
