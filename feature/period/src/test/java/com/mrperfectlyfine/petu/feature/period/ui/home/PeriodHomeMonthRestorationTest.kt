package com.mrperfectlyfine.petu.feature.period.ui.home

import android.os.Looper
import com.mrperfectlyfine.petu.feature.period.domain.sharing.PeriodPartnerRepository
import com.mrperfectlyfine.petu.feature.period.domain.sharing.PeriodSharedRecord
import com.mrperfectlyfine.petu.feature.period.domain.sharing.periodPartnerJson
import com.mrperfectlyfine.petu.feature.period.data.model.PeriodPartnerLink
import com.mrperfectlyfine.petu.feature.period.data.model.PeriodPartnerRecord
import kotlinx.coroutines.runBlocking
import org.mockito.kotlin.verify
import org.mockito.kotlin.never
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import com.mrperfectlyfine.petu.core.common.LocalDateSource
import com.mrperfectlyfine.petu.core.common.LocalDay
import com.mrperfectlyfine.petu.core.ui.feedback.ActionFeedback
import com.mrperfectlyfine.petu.feature.period.data.model.CycleEntry
import com.mrperfectlyfine.petu.feature.period.data.model.SymptomLog
import com.mrperfectlyfine.petu.feature.period.data.model.SymptomTag
import com.mrperfectlyfine.petu.feature.period.domain.model.CycleStats
import com.mrperfectlyfine.petu.feature.period.domain.model.CycleCalculator
import com.mrperfectlyfine.petu.feature.period.domain.repository.PeriodRepository
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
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
    private val days = MutableStateFlow(LocalDay(LocalDate.of(2026, 1, 15), ZoneId.of("UTC")))
    private val localDateSource = mock<LocalDateSource>().also { whenever(it.current).thenReturn(days) }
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
        whenever(it.getCycleProjections(any(), any())).thenReturn(flowOf(emptyList()))
        whenever(it.getRetrospectiveOvulations(any())).thenReturn(flowOf(emptyList()))
        whenever(it.getAllSymptomLogs()).thenReturn(flowOf(listOf(
            SymptomLog(10, december.plusDays(2), SymptomTag.FATIGUE, "Saved December note"),
            SymptomLog(11, january.plusDays(2), SymptomTag.HEADACHE, "Saved January note"),
        )))
    }

    private fun model(repository: PeriodRepository, handle: SavedStateHandle, partners: PeriodPartnerRepository? = null): PeriodHomeViewModel =
        PeriodHomeViewModel(repository, ActionFeedback(), handle, localDateSource, partners = partners).also {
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

    @Test
    fun `retained home advances cycle stats and ongoing shading while keeping the browsed month`() {
        val start = LocalDate.of(2025, 12, 30)
        val futureStart = LocalDate.of(2026, 1, 15)
        val ongoing = listOf(CycleEntry(3, start, null), CycleEntry(4, futureStart, futureStart.plusDays(2)))
        val savedFutureDates = (0L..2L).map { futureStart.plusDays(it) }.toSet()
        days.value = LocalDay(LocalDate.of(2025, 12, 31), ZoneId.of("UTC"))
        val repository = repository(flowOf(ongoing))
        whenever(repository.getCycleStats(any())).thenAnswer { call ->
            flowOf(CycleCalculator.computeStats(ongoing, call.getArgument(0), 33, 7))
        }
        whenever(repository.getCycleProjections(any(), any())).thenAnswer { call ->
            flowOf(CycleCalculator.projectFutureCycles(ongoing, call.getArgument(0), 33, 7, call.getArgument(1)))
        }
        whenever(repository.getRetrospectiveOvulations(any())).thenAnswer { call ->
            flowOf(CycleCalculator.retrospectiveOvulations(ongoing, call.getArgument(0)))
        }
        val handle = SavedStateHandle(mapOf("period.browsedMonth" to "2026-01"))
        val retained = model(repository, handle)
        assertEquals(2, retained.state.value.stats.currentDayOfCycle)
        assertEquals(savedFutureDates, retained.state.value.periodDatesInMonth)
        assertEquals(setOf(LocalDate.of(2026, 1, 18)), retained.state.value.ovulationDatesInMonth)

        val nextDay = LocalDate.of(2026, 1, 1)
        days.value = LocalDay(nextDay, ZoneId.of("UTC"))
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(nextDay, retained.state.value.today)
        assertEquals(3, retained.state.value.stats.currentDayOfCycle)
        assertEquals(savedFutureDates + nextDay, retained.state.value.periodDatesInMonth)
        assertEquals(YearMonth.of(2026, 1), retained.state.value.month)
        assertEquals("2026-01", handle.get<String>("period.browsedMonth"))
        assertEquals(ongoing, retained.state.value.entries)

        // A durable future row becomes a started cycle without any Room emission.
        // Both projections and retrospective windows must use this same new date.
        days.value = LocalDay(futureStart, ZoneId.of("UTC"))
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(1, retained.state.value.stats.currentDayOfCycle)
        assertEquals(setOf(nextDay), retained.state.value.ovulationDatesInMonth)
        assertEquals(YearMonth.of(2026, 1), retained.state.value.month)
        assertEquals(ongoing, retained.state.value.entries)
    }
    @Test fun partnerCalendarUsesOnlyConsentedPartnerHistoryAndNeverEditsOwnData() = runBlocking {
        val link = PeriodPartnerLink("link", "local", "peer", "Sam", "pin", "stream", status = PeriodPartnerLink.ACCEPTED,
            remoteSharing = true, remoteConsentRevision = 1)
        val links = MutableStateFlow(listOf(link))
        val sharedCycles = listOf(
            PeriodSharedRecord.Cycle(1, LocalDate.of(2025, 12, 1), LocalDate.of(2025, 12, 5)),
            PeriodSharedRecord.Cycle(2, LocalDate.of(2025, 12, 29), LocalDate.of(2026, 1, 2)),
        )
        val symptom = PeriodSharedRecord.Symptoms(LocalDate.of(2026, 1, 7), listOf(SymptomTag.FATIGUE), "First note", listOf("Another note"))
        val records = MutableStateFlow((sharedCycles + symptom).map {
            PeriodPartnerRecord("link", it.key, 1, periodPartnerJson.encodeToString(PeriodSharedRecord.serializer(), it))
        } + PeriodPartnerRecord("another link", "cycle:9", 1, periodPartnerJson.encodeToString(PeriodSharedRecord.serializer(),
            PeriodSharedRecord.Cycle(9, january, january.plusDays(9)))))
        val partners = mock<PeriodPartnerRepository>()
        whenever(partners.links).thenReturn(links); whenever(partners.records).thenReturn(records)
        val own = repository(flowOf(rows)); val handle = SavedStateHandle(mapOf("period.browsedMonth" to "2026-01"))
        val vm = model(own, handle, partners)
        vm.showPartnerCalendar(true)
        assertTrue(vm.state.value.showPartner)
        assertTrue(vm.state.value.partnerCalendarAvailable)
        assertEquals(rows, vm.state.value.entries)
        assertEquals(setOf(LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 2)), vm.state.value.periodDatesInMonth)
        assertTrue(LocalDate.of(2026, 1, 26) in vm.state.value.predictedPeriodDatesInMonth)
        assertTrue(LocalDate.of(2026, 1, 12) in vm.state.value.ovulationDatesInMonth)
        assertTrue(LocalDate.of(2026, 1, 7) in vm.state.value.fertileWindowDatesInMonth)
        assertEquals(5, vm.state.value.stats.averagePeriodLengthDays) // Never the owner's 7-day override.
        assertTrue(vm.state.value.partnerSymptoms[symptom.date]!!.contains("Another note"))
        vm.onLogPeriod(null, january, january)
        verify(own, never()).upsertCycleEntry(any())
        val restored = model(own, recreatedHandle(handle), partners)
        assertTrue(restored.state.value.showPartner)
        assertEquals(YearMonth.of(2026, 1), restored.state.value.month)
        links.value = listOf(link.copy(remoteSharing = false, remoteConsentRevision = 2))
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse(restored.state.value.partnerCalendarAvailable)
        assertFalse(restored.state.value.showPartner)
        assertEquals(setOf(january, january.plusDays(1)), restored.state.value.periodDatesInMonth)
        assertTrue(restored.state.value.partnerSymptoms.isEmpty())
        links.value = listOf(link)
        records.value = emptyList()
        shadowOf(Looper.getMainLooper()).idle()
        restored.showPartnerCalendar(true)
        assertFalse(restored.state.value.partnerCalendarAvailable)
        assertFalse(restored.state.value.showPartner)
        links.value = listOf(link.copy(status = PeriodPartnerLink.ENDED))
        shadowOf(Looper.getMainLooper()).idle()
        assertFalse(restored.state.value.showPartner)
        assertEquals(rows, restored.state.value.entries)
        assertEquals(setOf(january, january.plusDays(1)), restored.state.value.periodDatesInMonth)
        verify(own, never()).upsertCycleEntry(any())
        Unit
    }

}
