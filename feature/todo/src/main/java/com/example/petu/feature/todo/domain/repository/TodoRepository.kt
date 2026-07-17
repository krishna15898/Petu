package com.example.petu.feature.todo.domain.repository

import com.example.petu.feature.todo.data.model.Task
import com.example.petu.feature.todo.data.model.TaskList
import com.example.petu.feature.todo.domain.reminder.UpcomingReminder
import kotlinx.coroutines.flow.Flow
import java.time.Instant

interface TodoRepository {
    fun getActiveTaskLists(): Flow<List<TaskList>>
    suspend fun getTaskListById(id: Long): TaskList?
    suspend fun upsertTaskList(taskList: TaskList): Long
    suspend fun archiveTaskList(id: Long)

    fun getOpenTasksForList(listId: Long): Flow<List<Task>>
    fun getAllOpenTasks(): Flow<List<Task>>
    suspend fun getTaskById(id: Long): Task?
    suspend fun upsertTask(task: Task): Long
    suspend fun deleteTask(id: Long)

    /**
     * Marks [id] complete. If it recurs, inserts the next occurrence (materialize-on-
     * complete - see docs/super-app/04-feature-specs/todo.md, no infinite-series table).
     */
    suspend fun completeTask(id: Long)

    /** The single soonest-due (dueAt - reminderOffsetMin) open task with a reminder set, if any is still upcoming. */
    suspend fun findNextReminder(now: Instant = Instant.now()): UpcomingReminder?

    /** Unfiltered snapshots (including archived lists / completed tasks) - used by backup export. */
    suspend fun getAllTaskListsSnapshot(): List<TaskList>
    suspend fun getAllTasksSnapshot(): List<Task>

    /** Used by backup import to restore a full snapshot. */
    suspend fun replaceAllTaskLists(taskLists: List<TaskList>)
    suspend fun replaceAllTasks(tasks: List<Task>)
}
