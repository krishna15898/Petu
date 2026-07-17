package com.example.petu.feature.todo.domain.repository

import com.example.petu.feature.todo.data.model.Task
import com.example.petu.feature.todo.data.model.TaskList
import kotlinx.coroutines.flow.Flow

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
}
