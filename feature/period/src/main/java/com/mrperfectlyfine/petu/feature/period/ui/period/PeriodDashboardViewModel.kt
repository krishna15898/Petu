package com.mrperfectlyfine.petu.feature.period.ui.period

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mrperfectlyfine.petu.core.common.LocalDateSource
import com.mrperfectlyfine.petu.feature.period.domain.repository.PeriodRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import javax.inject.Inject

data class PeriodDashboardSummary(
    val today: LocalDate = LocalDate.now(),
    val currentDayOfCycle: Int? = null,
    val nextPeriodInDays: Long? = null,
    val futureLoggedPeriodStart: LocalDate? = null,
    val isOnPeriod: Boolean = false,
    val averageCycleDays: Int? = null,
    val averagePeriodDays: Int? = null,
    val fertileWindowStart: LocalDate? = null,
    val fertileWindowEnd: LocalDate? = null,
)

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class PeriodDashboardViewModel @Inject constructor(
    repository: PeriodRepository,
    localDateSource: LocalDateSource,
) : ViewModel() {

    private val _summary = MutableStateFlow(PeriodDashboardSummary(today = localDateSource.current.value.date))
    val summary = _summary.asStateFlow()

    init {
        viewModelScope.launch {
            localDateSource.current.flatMapLatest { day ->
                repository.getCycleStats(day.date).map { stats -> day.date to stats }
            }.collect { (today, stats) ->
                _summary.value = PeriodDashboardSummary(
                    today = today,
                    currentDayOfCycle = stats.currentDayOfCycle,
                    nextPeriodInDays = stats.nextPeriodEstimate?.let { ChronoUnit.DAYS.between(today, it) },
                    futureLoggedPeriodStart = stats.futureLoggedPeriodStart,
                    isOnPeriod = stats.isOnPeriod,
                    averageCycleDays = stats.averageCycleLengthDays,
                    averagePeriodDays = stats.averagePeriodLengthDays,
                    fertileWindowStart = stats.fertileWindowStart,
                    fertileWindowEnd = stats.fertileWindowEnd,
                )
            }
        }
    }
}
