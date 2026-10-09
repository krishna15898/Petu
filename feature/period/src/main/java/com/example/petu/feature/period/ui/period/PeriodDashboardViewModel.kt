package com.example.petu.feature.period.ui.period

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.petu.feature.period.domain.repository.PeriodRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import javax.inject.Inject

data class PeriodDashboardSummary(
    val currentDayOfCycle: Int? = null,
    val nextPeriodInDays: Long? = null,
    val futureLoggedPeriodStart: LocalDate? = null,
)

@HiltViewModel
class PeriodDashboardViewModel @Inject constructor(
    repository: PeriodRepository,
) : ViewModel() {

    private val _summary = MutableStateFlow(PeriodDashboardSummary())
    val summary = _summary.asStateFlow()

    init {
        viewModelScope.launch {
            repository.getCycleStats().collect { stats ->
                _summary.value = PeriodDashboardSummary(
                    currentDayOfCycle = stats.currentDayOfCycle,
                    nextPeriodInDays = stats.nextPeriodEstimate?.let { ChronoUnit.DAYS.between(LocalDate.now(), it) },
                    futureLoggedPeriodStart = stats.futureLoggedPeriodStart,
                )
            }
        }
    }
}
