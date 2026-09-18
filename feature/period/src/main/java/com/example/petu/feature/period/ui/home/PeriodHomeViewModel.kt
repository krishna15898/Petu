package com.example.petu.feature.period.ui.home

import androidx.lifecycle.viewModelScope
import com.example.petu.core.ui.feedback.ActionFeedback
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.feature.period.data.model.CycleEntry
import com.example.petu.feature.period.data.model.SymptomLog
import com.example.petu.feature.period.domain.model.CycleProjection
import com.example.petu.feature.period.domain.model.CycleStats
import com.example.petu.feature.period.domain.model.OvulationWindow
import com.example.petu.feature.period.domain.repository.PeriodRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import javax.inject.Inject

data class PeriodHomeUiState(
    val month: YearMonth = YearMonth.now(),
    val periodDatesInMonth: Set<LocalDate> = emptySet(),
    val predictedPeriodDatesInMonth: Set<LocalDate> = emptySet(),
    val ovulationDatesInMonth: Set<LocalDate> = emptySet(),
    val fertileWindowDatesInMonth: Set<LocalDate> = emptySet(),
    val symptomDatesInMonth: Set<LocalDate> = emptySet(),
    val stats: CycleStats = CycleStats(),
    val openCycle: CycleEntry? = null,
    /** Retain complete entries so tapping a day can edit its existing period. */
    val entries: List<CycleEntry> = emptyList(),
)

/** Everything a month recompute needs, besides the target month itself - cached so
 * onPreviousMonth/onNextMonth can re-slice into a different month without a fresh
 * round-trip through every flow just to change which window of it is visible. */
private data class LoadedData(
    val entries: List<CycleEntry> = emptyList(),
    val stats: CycleStats = CycleStats(),
    val projections: List<CycleProjection> = emptyList(),
    val retrospective: List<OvulationWindow> = emptyList(),
    val symptomLogs: List<SymptomLog> = emptyList(),
)

@HiltViewModel
class PeriodHomeViewModel @Inject constructor(
    private val repository: PeriodRepository,
    private val feedback: ActionFeedback,
) : PetuViewModel<PeriodHomeUiState, Nothing>(PeriodHomeUiState()) {

    private var loaded = LoadedData()

    init {
        viewModelScope.launch {
            combine(
                repository.getAllCycleEntries(),
                repository.getCycleStats(),
                repository.getCycleProjections(),
                repository.getRetrospectiveOvulations(),
                repository.getAllSymptomLogs(),
            ) { entries, stats, projections, retrospective, symptomLogs ->
                LoadedData(entries, stats, projections, retrospective, symptomLogs)
            }.collect { data ->
                loaded = data
                setState { recomputeForMonth(month, data) }
            }
        }
    }

    fun onPreviousMonth() = setState { recomputeForMonth(month.minusMonths(1), loaded) }
    fun onNextMonth() = setState { recomputeForMonth(month.plusMonths(1), loaded) }

    /** Registers a new period, or saves edits to an existing one selected from the calendar. */
    fun onLogPeriod(id: Long?, startDate: LocalDate, endDate: LocalDate?) {
        viewModelScope.launch {
            repository.upsertCycleEntry(CycleEntry(id = id ?: 0, startDate = startDate, endDate = endDate))
            feedback.show(if (id == null) "Period logged" else "Period updated")
        }
    }

    private fun PeriodHomeUiState.recomputeForMonth(newMonth: YearMonth, data: LoadedData): PeriodHomeUiState {
        val today = LocalDate.now()
        val monthStart = newMonth.atDay(1)
        val monthEnd = newMonth.atEndOfMonth()

        return copy(
            month = newMonth,
            periodDatesInMonth = periodDatesForMonth(data.entries, monthStart, monthEnd, today),
            predictedPeriodDatesInMonth = predictedPeriodDatesForMonth(data.projections, monthStart, monthEnd),
            ovulationDatesInMonth = ovulationDatesForMonth(data.projections, data.retrospective, monthStart, monthEnd),
            fertileWindowDatesInMonth = fertileWindowDatesForMonth(data.projections, data.retrospective, monthStart, monthEnd),
            symptomDatesInMonth = data.symptomLogs
                .map { it.date }
                .filter { !it.isBefore(monthStart) && !it.isAfter(monthEnd) }
                .toSet(),
            stats = data.stats,
            openCycle = data.entries.filter { it.endDate == null }.maxByOrNull { it.startDate },
            entries = data.entries,
        )
    }

    /** Every logged day within [monthStart, monthEnd] - from each entry's startDate through (endDate ?: today). */
    private fun periodDatesForMonth(
        entries: List<CycleEntry>,
        monthStart: LocalDate,
        monthEnd: LocalDate,
        today: LocalDate,
    ): Set<LocalDate> = entries
        .flatMap { entry ->
            val end = entry.endDate ?: today
            if (end.isBefore(entry.startDate)) {
                emptyList()
            } else {
                generateSequence(entry.startDate) { it.plusDays(1) }.takeWhile { !it.isAfter(end) }.toList()
            }
        }
        .filter { !it.isBefore(monthStart) && !it.isAfter(monthEnd) }
        .toSet()

    private fun predictedPeriodDatesForMonth(
        projections: List<CycleProjection>,
        monthStart: LocalDate,
        monthEnd: LocalDate,
    ): Set<LocalDate> = projections
        .flatMap { projection ->
            generateSequence(projection.periodStart) { it.plusDays(1) }.takeWhile { !it.isAfter(projection.periodEnd) }
        }
        .filter { !it.isBefore(monthStart) && !it.isAfter(monthEnd) }
        .toSet()

    private fun ovulationDatesForMonth(
        projections: List<CycleProjection>,
        retrospective: List<OvulationWindow>,
        monthStart: LocalDate,
        monthEnd: LocalDate,
    ): Set<LocalDate> = (projections.map { it.ovulationWindow.ovulationDate } + retrospective.map { it.ovulationDate })
        .filter { !it.isBefore(monthStart) && !it.isAfter(monthEnd) }
        .toSet()

    private fun fertileWindowDatesForMonth(
        projections: List<CycleProjection>,
        retrospective: List<OvulationWindow>,
        monthStart: LocalDate,
        monthEnd: LocalDate,
    ): Set<LocalDate> = (projections.map { it.ovulationWindow } + retrospective)
        .flatMap { window ->
            generateSequence(window.fertileWindowStart) { it.plusDays(1) }.takeWhile { !it.isAfter(window.fertileWindowEnd) }
        }
        .filter { !it.isBefore(monthStart) && !it.isAfter(monthEnd) }
        .toSet()
}
