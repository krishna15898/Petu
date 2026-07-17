package com.example.petu.feature.todo.ui.todo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.petu.feature.todo.domain.repository.TodoRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

data class TodoDashboardSummary(
    val dueToday: Int = 0,
    val overdue: Int = 0,
    val topTitles: List<String> = emptyList(),
)

@HiltViewModel
class TodoDashboardViewModel @Inject constructor(
    repository: TodoRepository,
) : ViewModel() {

    private val _summary = MutableStateFlow(TodoDashboardSummary())
    val summary = _summary.asStateFlow()

    init {
        viewModelScope.launch {
            repository.getAllOpenTasks().collect { tasks ->
                val zone = ZoneId.systemDefault()
                val today = LocalDate.now()
                val startOfToday = today.atStartOfDay(zone).toInstant()
                val startOfTomorrow = today.plusDays(1).atStartOfDay(zone).toInstant()
                val overdueCount = tasks.count { it.dueAt != null && it.dueAt < startOfToday }
                val dueToday = tasks.filter { it.dueAt != null && it.dueAt >= startOfToday && it.dueAt < startOfTomorrow }
                _summary.value = TodoDashboardSummary(
                    dueToday = dueToday.size,
                    overdue = overdueCount,
                    topTitles = dueToday.take(3).map { it.title },
                )
            }
        }
    }
}
