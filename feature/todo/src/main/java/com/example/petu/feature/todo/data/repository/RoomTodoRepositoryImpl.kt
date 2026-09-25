package com.example.petu.feature.todo.data.repository

import com.example.petu.core.backup.AutoBackupScheduler
import com.example.petu.feature.todo.data.db.TaskDao
import com.example.petu.feature.todo.data.db.TaskListDao
import com.example.petu.feature.todo.data.model.Task
import com.example.petu.feature.todo.data.model.TaskList
import com.example.petu.feature.todo.domain.reminder.UpcomingReminder
import com.example.petu.feature.todo.domain.repository.TodoRepository
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.temporal.ChronoUnit
import javax.inject.Inject

class RoomTodoRepositoryImpl @Inject constructor(
    private val taskListDao: TaskListDao,
    private val taskDao: TaskDao,
    private val autoBackupScheduler: AutoBackupScheduler,
) : TodoRepository {

    override fun getActiveTaskLists(): Flow<List<TaskList>> = taskListDao.getAllActive()
    override suspend fun getTaskListById(id: Long): TaskList? = taskListDao.getById(id)
    override suspend fun upsertTaskList(taskList: TaskList): Long =
        taskListDao.upsert(taskList).also { autoBackupScheduler.requestBackup() }

    override suspend fun archiveTaskList(id: Long) {
        taskListDao.archive(id)
        autoBackupScheduler.requestBackup()
    }

    override fun getOpenTasksForList(listId: Long): Flow<List<Task>> = taskDao.getOpenForList(listId)
    override fun getAllOpenTasks(): Flow<List<Task>> = taskDao.getAllOpen()
    override suspend fun getTaskById(id: Long): Task? = taskDao.getById(id)

    override suspend fun upsertTask(task: Task): Long =
        taskDao.upsert(task.copy(updatedAt = Instant.now())).also { autoBackupScheduler.requestBackup() }

    override suspend fun deleteTask(id: Long) {
        taskDao.deleteById(id)
        autoBackupScheduler.requestBackup()
    }

    override suspend fun completeTask(id: Long) {
        val task = taskDao.getById(id) ?: return
        val now = Instant.now()
        taskDao.upsert(task.copy(completedAt = now, updatedAt = now))

        val recurrence = task.recurrence
        if (recurrence != null) {
            val nextDueAt = recurrence.nextOccurrenceAfter(task.dueAt ?: now)
            taskDao.upsert(
                task.copy(
                    id = 0,
                    dueAt = nextDueAt,
                    completedAt = null,
                    createdAt = now,
                    updatedAt = now,
                )
            )
        }
        autoBackupScheduler.requestBackup()
    }

    override suspend fun findNextReminder(now: Instant): UpcomingReminder? =
        taskDao.getOpenWithReminders()
            .mapNotNull { task ->
                val dueAt = task.dueAt ?: return@mapNotNull null
                val offset = task.reminderOffsetMin ?: return@mapNotNull null
                val reminderAt = dueAt.minus(offset.toLong(), ChronoUnit.MINUTES)
                if (reminderAt.isAfter(now)) UpcomingReminder(task.id, reminderAt) else null
            }
            .minByOrNull { it.at }

    override suspend fun getAllTaskListsSnapshot(): List<TaskList> = taskListDao.getAll()
    override suspend fun getAllTasksSnapshot(): List<Task> = taskDao.getAll()

    override suspend fun replaceAllTaskLists(taskLists: List<TaskList>) {
        taskListDao.replaceAll(taskLists)
        autoBackupScheduler.requestBackup()
    }

    override suspend fun replaceAllTasks(tasks: List<Task>) {
        taskDao.replaceAll(tasks)
        autoBackupScheduler.requestBackup()
    }
}
