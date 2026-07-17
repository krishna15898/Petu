package com.example.petu.feature.period.ui.home

import androidx.lifecycle.viewModelScope
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.feature.period.data.model.CycleEntry
import com.example.petu.feature.period.domain.model.CycleStats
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
    val stats: CycleStats = CycleStats(),
)

@HiltViewModel
class PeriodHomeViewModel @Inject constructor(
    private val repository: PeriodRepository,
) : PetuViewModel<PeriodHomeUiState, Nothing>(PeriodHomeUiState()) {

    init {
        viewModelScope.launch {
            combine(repository.getAllCycleEntries(), repository.getCycleStats()) { entries, stats -> entries to stats }
                .collect { (entries, stats) ->
                    val today = LocalDate.now()
                    setState {
                        copy(
                            periodDatesInMonth = periodDatesForMonth(entries, month, today),
                            stats = stats,
                        )
                    }
                }
        }
    }

    fun onLogPeriodStart() {
        viewModelScope.launch {
            repository.upsertCycleEntry(CycleEntry(startDate = LocalDate.now()))
        }
    }

    fun onLogPeriodEnd() {
        viewModelScope.launch {
            val mostRecent = repository.getAllCycleEntries().first().maxByOrNull { it.startDate } ?: return@launch
            if (mostRecent.endDate == null) {
                repository.upsertCycleEntry(mostRecent.copy(endDate = LocalDate.now()))
            }
        }
    }

    /** Every logged day within [month] - from each entry's startDate through (endDate ?: today). */
    private fun periodDatesForMonth(entries: List<CycleEntry>, month: YearMonth, today: LocalDate): Set<LocalDate> {
        val monthStart = month.atDay(1)
        val monthEnd = month.atEndOfMonth()
        return entries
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
    }
}
