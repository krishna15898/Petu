package com.example.petu.feature.todo.ui.home

import androidx.lifecycle.viewModelScope
import com.example.petu.core.ui.feedback.ActionFeedback
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.feature.todo.data.model.Task
import com.example.petu.feature.todo.data.model.TaskList
import com.example.petu.feature.todo.domain.repository.TodoRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

data class TodoHomeUiState(
    val taskLists: List<TaskList> = emptyList(),
    val selectedListId: Long? = null,
    val overdue: List<Task> = emptyList(),
    val dueToday: List<Task> = emptyList(),
    val noDate: List<Task> = emptyList(),
    val quickAddText: String = "",
)

@HiltViewModel
class TodoHomeViewModel @Inject constructor(
    private val repository: TodoRepository,
    private val feedback: ActionFeedback,
) : PetuViewModel<TodoHomeUiState, Nothing>(TodoHomeUiState()) {

    init {
        viewModelScope.launch {
            // Bootstrap a default list so quick-add always has somewhere to put a task -
            // list management (create/rename/reorder) is a later slice, not this one.
            if (repository.getActiveTaskLists().first().isEmpty()) {
                repository.upsertTaskList(TaskList(name = "My Tasks", order = 0))
            }
        }
        viewModelScope.launch {
            combine(repository.getActiveTaskLists(), repository.getAllOpenTasks()) { lists, tasks -> lists to tasks }
                .collect { (lists, tasks) ->
                    val (overdue, dueToday, noDate) = groupTasks(tasks, LocalDate.now(), ZoneId.systemDefault())
                    setState {
                        copy(
                            taskLists = lists,
                            selectedListId = selectedListId ?: lists.firstOrNull()?.id,
                            overdue = overdue,
                            dueToday = dueToday,
                            noDate = noDate,
                        )
                    }
                }
        }
    }

    fun onQuickAddTextChanged(text: String) = setState { copy(quickAddText = text) }

    fun onSelectList(listId: Long) = setState { copy(selectedListId = listId) }

    fun onQuickAddSubmit() {
        val title = state.value.quickAddText.trim()
        val listId = state.value.selectedListId
        if (title.isEmpty() || listId == null) return
        viewModelScope.launch {
            val now = Instant.now()
            repository.upsertTask(Task(listId = listId, title = title, createdAt = now, updatedAt = now))
            feedback.show("Task added")
        }
        setState { copy(quickAddText = "") }
    }

    fun onToggleComplete(taskId: Long) {
        viewModelScope.launch {
            repository.completeTask(taskId)
            feedback.show("Task completed")
        }
    }

    private fun groupTasks(
        tasks: List<Task>,
        today: LocalDate,
        zone: ZoneId,
    ): Triple<List<Task>, List<Task>, List<Task>> {
        val startOfToday = today.atStartOfDay(zone).toInstant()
        val startOfTomorrow = today.plusDays(1).atStartOfDay(zone).toInstant()
        val overdue = tasks.filter { it.dueAt != null && it.dueAt < startOfToday }
        val dueToday = tasks.filter { it.dueAt != null && it.dueAt >= startOfToday && it.dueAt < startOfTomorrow }
        val noDate = tasks.filter { it.dueAt == null }
        return Triple(overdue, dueToday, noDate)
    }
}
