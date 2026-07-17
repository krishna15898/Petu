package com.example.petu.feature.todo.domain.service

import com.example.petu.core.miniapp.BackupContributor
import com.example.petu.core.miniapp.BackupReadContext
import com.example.petu.core.miniapp.BackupWriteContext
import com.example.petu.feature.todo.data.model.Task
import com.example.petu.feature.todo.data.model.TaskList
import com.example.petu.feature.todo.domain.repository.TodoRepository
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
internal data class TodoBackupPayload(
    val taskLists: List<TaskList>,
    val tasks: List<Task>,
)

/**
 * Todo's participation in `:core:backup` (see docs/super-app/02-data-and-backup.md).
 * Todo never existed in the pre-v2 app, so there's no LegacyV1BackupImporter here -
 * nothing to migrate from.
 */
@Singleton
class TodoBackupContributor @Inject constructor(
    private val repository: TodoRepository,
) : BackupContributor {

    override val domain: String = "todo"
    override val version: Int = 1

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun export(ctx: BackupWriteContext): JsonElement {
        val payload = TodoBackupPayload(
            taskLists = repository.getAllTaskListsSnapshot(),
            tasks = repository.getAllTasksSnapshot(),
        )
        return json.encodeToJsonElement(payload)
    }

    override suspend fun import(payload: JsonElement, payloadVersion: Int, ctx: BackupReadContext) {
        val decoded = json.decodeFromJsonElement<TodoBackupPayload>(payload)
        // Lists first - tasks reference listId via foreign key.
        repository.replaceAllTaskLists(decoded.taskLists)
        repository.replaceAllTasks(decoded.tasks)
    }
}
