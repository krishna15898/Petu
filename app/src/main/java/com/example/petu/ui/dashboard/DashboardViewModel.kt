package com.example.petu.ui.dashboard

import com.example.petu.core.ui.mvi.PetuViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.LocalDate
import javax.inject.Inject

data class DashboardUiState(
    val today: LocalDate = LocalDate.now(),
)

sealed interface DashboardEffect

@HiltViewModel
class DashboardViewModel @Inject constructor() : PetuViewModel<DashboardUiState, DashboardEffect>(DashboardUiState())
