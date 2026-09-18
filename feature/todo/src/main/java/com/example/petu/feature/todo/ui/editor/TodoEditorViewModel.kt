package com.example.petu.feature.todo.ui.editor

import androidx.lifecycle.viewModelScope
import com.example.petu.core.ui.feedback.ActionFeedback
import com.example.petu.core.ui.mvi.PetuViewModel
import com.example.petu.feature.todo.data.model.Priority
import com.example.petu.feature.todo.data.model.Recurrence
import com.example.petu.feature.todo.data.model.Task
import com.example.petu.feature.todo.data.model.TaskList
import com.example.petu.feature.todo.domain.repository.TodoRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import javax.inject.Inject

enum class RecurrenceType { DAILY, WEEKLY, MONTHLY, YEARLY }

/** A few common reminder lead times - not every ChronoUnit combination, just what's actually useful. */
enum class ReminderOffset(val minutes: Int?, val label: String) {
    NONE(null, "No reminder"),
    AT_TIME(0, "At time of event"),
    MIN_10(10, "10 minutes before"),
    MIN_30(30, "30 minutes before"),
    HOUR_1(60, "1 hour before"),
    DAY_1(24 * 60, "1 day before"),
}

data class TodoEditorUiState(
    val taskId: Long? = null,
    val title: String = "",
    val notes: String = "",
    val listId: Long? = null,
    val taskLists: List<TaskList> = emptyList(),
    val dueDate: LocalDate? = null,
    val dueTime: LocalTime? = null,
    val priority: Priority = Priority.NONE,
    val recurrenceType: RecurrenceType? = null,
    val recurrenceWeeklyDays: Set<DayOfWeek> = emptySet(),
    val recurrenceMonthlyDay: Int = 1,
    val reminderOffset: ReminderOffset = ReminderOffset.NONE,
    val isLoaded: Boolean = false,
) {
    val isEditingExisting: Boolean get() = taskId != null
    val canSave: Boolean get() = title.isNotBlank() && listId != null
}

sealed interface TodoEditorEffect {
    data object NavigateBack : TodoEditorEffect
}

@HiltViewModel
class TodoEditorViewModel @Inject constructor(
    private val repository: TodoRepository,
    private val feedback: ActionFeedback,
) : PetuViewModel<TodoEditorUiState, TodoEditorEffect>(TodoEditorUiState()) {

    fun load(taskId: Long?) {
        viewModelScope.launch {
            val lists = repository.getActiveTaskLists().first()
            val existing = taskId?.let { repository.getTaskById(it) }
            val zone = ZoneId.systemDefault()

            if (existing != null) {
                val zoned = existing.dueAt?.atZone(zone)
                setState {
                    copy(
                        taskId = existing.id,
                        title = existing.title,
                        notes = existing.notes.orEmpty(),
                        listId = existing.listId,
                        taskLists = lists,
                        dueDate = zoned?.toLocalDate(),
                        dueTime = if (existing.isAllDay) null else zoned?.toLocalTime(),
                        priority = existing.priority,
                        recurrenceType = existing.recurrence?.toType(),
                        recurrenceWeeklyDays = (existing.recurrence as? Recurrence.Weekly)?.days ?: emptySet(),
                        recurrenceMonthlyDay = (existing.recurrence as? Recurrence.Monthly)?.dayOfMonth ?: 1,
                        reminderOffset = ReminderOffset.entries.find { it.minutes == existing.reminderOffsetMin }
                            ?: ReminderOffset.NONE,
                        isLoaded = true,
                    )
                }
            } else {
                setState { copy(taskLists = lists, listId = listId ?: lists.firstOrNull()?.id, isLoaded = true) }
            }
        }
    }

    fun onTitleChanged(title: String) = setState { copy(title = title) }
    fun onNotesChanged(notes: String) = setState { copy(notes = notes) }
    fun onListSelected(listId: Long) = setState { copy(listId = listId) }
    fun onPrioritySelected(priority: Priority) = setState { copy(priority = priority) }
    fun onReminderOffsetSelected(offset: ReminderOffset) = setState { copy(reminderOffset = offset) }

    fun onDueDateSelected(date: LocalDate?) = setState {
        // Clearing the date makes a time meaningless too.
        copy(dueDate = date, dueTime = if (date == null) null else dueTime)
    }

    fun onDueTimeSelected(time: LocalTime?) = setState { copy(dueTime = time) }

    fun onRecurrenceTypeSelected(type: RecurrenceType?) = setState { copy(recurrenceType = type) }

    fun onWeeklyDayToggled(day: DayOfWeek) = setState {
        copy(recurrenceWeeklyDays = if (day in recurrenceWeeklyDays) recurrenceWeeklyDays - day else recurrenceWeeklyDays + day)
    }

    fun onMonthlyDayChanged(day: Int) = setState { copy(recurrenceMonthlyDay = day.coerceIn(1, 31)) }

    fun onSave() {
        val current = state.value
        val listId = current.listId ?: return
        if (current.title.isBlank()) return

        viewModelScope.launch {
            val now = Instant.now()
            val zone = ZoneId.systemDefault()
            val isAllDay = current.dueDate != null && current.dueTime == null
            val dueAt = current.dueDate?.let { date ->
                if (current.dueTime != null) date.atTime(current.dueTime).atZone(zone).toInstant()
                else date.atStartOfDay(zone).toInstant()
            }

            val existing = current.taskId?.let { repository.getTaskById(it) }
            val task = Task(
                id = current.taskId ?: 0,
                listId = listId,
                title = current.title.trim(),
                notes = current.notes.trim().ifEmpty { null },
                dueAt = dueAt,
                isAllDay = isAllDay,
                priority = current.priority,
                recurrence = buildRecurrence(current),
                reminderOffsetMin = current.reminderOffset.minutes,
                completedAt = existing?.completedAt,
                createdAt = existing?.createdAt ?: now,
                updatedAt = now,
            )
            repository.upsertTask(task)
            feedback.show(if (current.isEditingExisting) "Task saved" else "Task added")
            sendEffect(TodoEditorEffect.NavigateBack)
        }
    }

    fun onDeleteClicked() {
        val id = state.value.taskId ?: return
        viewModelScope.launch {
            repository.deleteTask(id)
            feedback.show("Task deleted")
            sendEffect(TodoEditorEffect.NavigateBack)
        }
    }

    private fun buildRecurrence(state: TodoEditorUiState): Recurrence? = when (state.recurrenceType) {
        null -> null
        RecurrenceType.DAILY -> Recurrence.Daily()
        RecurrenceType.WEEKLY -> state.recurrenceWeeklyDays.takeIf { it.isNotEmpty() }?.let { Recurrence.Weekly(it) }
        RecurrenceType.MONTHLY -> Recurrence.Monthly(state.recurrenceMonthlyDay)
        RecurrenceType.YEARLY -> Recurrence.Yearly()
    }

    private fun Recurrence.toType(): RecurrenceType = when (this) {
        is Recurrence.Daily -> RecurrenceType.DAILY
        is Recurrence.Weekly -> RecurrenceType.WEEKLY
        is Recurrence.Monthly -> RecurrenceType.MONTHLY
        is Recurrence.Yearly -> RecurrenceType.YEARLY
    }
}
