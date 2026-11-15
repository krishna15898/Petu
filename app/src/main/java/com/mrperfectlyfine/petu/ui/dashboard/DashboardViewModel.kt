package com.mrperfectlyfine.petu.ui.dashboard

import androidx.lifecycle.viewModelScope
import com.mrperfectlyfine.petu.core.common.LocalDateSource
import com.mrperfectlyfine.petu.core.ui.mvi.PetuViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.launch

data class DashboardUiState(
    val today: LocalDate,
)

sealed interface DashboardEffect

@HiltViewModel
class DashboardViewModel @Inject constructor(
    dates: LocalDateSource,
) : PetuViewModel<DashboardUiState, DashboardEffect>(DashboardUiState(today = dates.current.value.date)) {
    init {
        viewModelScope.launch {
            dates.current.collect { day -> setState { copy(today = day.date) } }
        }
    }
}
