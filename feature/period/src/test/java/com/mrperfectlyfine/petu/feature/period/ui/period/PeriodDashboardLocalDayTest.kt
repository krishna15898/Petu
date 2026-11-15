package com.mrperfectlyfine.petu.feature.period.ui.period

import android.os.Looper
import androidx.lifecycle.ViewModelStore
import com.mrperfectlyfine.petu.core.common.LocalDateSource
import com.mrperfectlyfine.petu.core.common.LocalDay
import com.mrperfectlyfine.petu.feature.period.data.model.CycleEntry
import com.mrperfectlyfine.petu.feature.period.domain.model.CycleCalculator
import com.mrperfectlyfine.petu.feature.period.domain.repository.PeriodRepository
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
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
class PeriodDashboardLocalDayTest {
    @Test
    fun `retained dashboard refreshes cycle day and countdown from the same local day`() {
        val start = LocalDate.of(2026, 10, 4)
        val rows = listOf(CycleEntry(1, start, start.plusDays(7)))
        val days = MutableStateFlow(LocalDay(LocalDate.of(2026, 10, 9), ZoneId.of("UTC")))
        val source = mock<LocalDateSource>().also { whenever(it.current).thenReturn(days) }
        val repository = mock<PeriodRepository>()
        whenever(repository.getCycleStats(any())).thenAnswer { call ->
            flowOf(CycleCalculator.computeStats(rows, call.getArgument(0), 33, 7))
        }
        val store = ViewModelStore()
        try {
            val retained = PeriodDashboardViewModel(repository, source)
            store.put("dashboard", retained)
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(6, retained.summary.value.currentDayOfCycle)
            assertEquals(28L, retained.summary.value.nextPeriodInDays)

            days.value = LocalDay(LocalDate.of(2026, 10, 10), ZoneId.of("UTC"))
            shadowOf(Looper.getMainLooper()).idle()

            assertEquals(7, retained.summary.value.currentDayOfCycle)
            assertEquals(27L, retained.summary.value.nextPeriodInDays)
        } finally {
            store.clear()
        }
    }
}
