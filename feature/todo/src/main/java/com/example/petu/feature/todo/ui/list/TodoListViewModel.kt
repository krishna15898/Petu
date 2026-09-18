package com.example.petu.feature.todo.ui.list

import androidx.lifecycle.viewModelScope
import com.example.petu.core.ui.feedback.ActionFeedback
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.feature.todo.data.model.Task
import com.example.petu.feature.todo.domain.repository.TodoRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import javax.inject.Inject

data class TodoListUiState(
    val listName: String = "",
    val tasks: List<Task> = emptyList(),
)

@HiltViewModel
class TodoListViewModel @Inject constructor(
    private val repository: TodoRepository,
    private val feedback: ActionFeedback,
) : PetuViewModel<TodoListUiState, Nothing>(TodoListUiState()) {

    private var loadJob: Job? = null

    fun load(listId: Long) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val list = repository.getTaskListById(listId)
            setState { copy(listName = list?.name ?: "") }
            repository.getOpenTasksForList(listId).collect { tasks ->
                setState { copy(tasks = tasks) }
            }
        }
    }

    fun onToggleComplete(taskId: Long) {
        viewModelScope.launch {
            repository.completeTask(taskId)
            feedback.show("Task completed")
        }
    }
}
