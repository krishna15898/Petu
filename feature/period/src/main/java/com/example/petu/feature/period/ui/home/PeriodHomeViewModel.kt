package com.example.petu.feature.period.ui.home

import androidx.lifecycle.viewModelScope
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.feature.period.data.model.CycleEntry
import com.example.petu.feature.period.domain.model.CycleCalculator
import com.example.petu.feature.period.domain.model.CycleProjection
import com.example.petu.feature.period.domain.model.CycleStats
import com.example.petu.feature.period.domain.model.OvulationWindow
import com.example.petu.feature.period.domain.repository.PeriodRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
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
    val stats: CycleStats = CycleStats(),
    val openCycle: CycleEntry? = null,
)

@HiltViewModel
class PeriodHomeViewModel @Inject constructor(
    private val repository: PeriodRepository,
) : PetuViewModel<PeriodHomeUiState, Nothing>(PeriodHomeUiState()) {

    init {
        viewModelScope.launch {
            combine(repository.getAllCycleEntries(), repository.getCycleStats()) { entries, stats -> entries to stats }
                .collect { (entries, stats) ->
                    setState { recomputeForMonth(month, entries, stats) }
                }
        }
    }

    fun onPreviousMonth() {
        viewModelScope.launch {
            val entries = repository.getAllCycleEntries().first()
            val stats = repository.getCycleStats().first()
            setState { recomputeForMonth(month.minusMonths(1), entries, stats) }
        }
    }

    fun onNextMonth() {
        viewModelScope.launch {
            val entries = repository.getAllCycleEntries().first()
            val stats = repository.getCycleStats().first()
            setState { recomputeForMonth(month.plusMonths(1), entries, stats) }
        }
    }

    /** Registers a new period, or saves edits to the currently-open one - the single
     * "Log period" entry point covers both, mirroring [PeriodHistoryViewModel.onSaveCycle]. */
    fun onLogPeriod(id: Long?, startDate: LocalDate, endDate: LocalDate?) {
        viewModelScope.launch {
            repository.upsertCycleEntry(CycleEntry(id = id ?: 0, startDate = startDate, endDate = endDate))
        }
    }

    private fun PeriodHomeUiState.recomputeForMonth(
        newMonth: YearMonth,
        entries: List<CycleEntry>,
        stats: CycleStats,
    ): PeriodHomeUiState {
        val today = LocalDate.now()
        val monthStart = newMonth.atDay(1)
        val monthEnd = newMonth.atEndOfMonth()
        val projections = CycleCalculator.projectFutureCycles(entries)
        val retrospective = CycleCalculator.retrospectiveOvulations(entries)

        return copy(
            month = newMonth,
            periodDatesInMonth = periodDatesForMonth(entries, monthStart, monthEnd, today),
            predictedPeriodDatesInMonth = predictedPeriodDatesForMonth(projections, monthStart, monthEnd),
            ovulationDatesInMonth = ovulationDatesForMonth(projections, retrospective, monthStart, monthEnd),
            fertileWindowDatesInMonth = fertileWindowDatesForMonth(projections, retrospective, monthStart, monthEnd),
            stats = stats,
            openCycle = entries.filter { it.endDate == null }.maxByOrNull { it.startDate },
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
