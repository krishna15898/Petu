package com.example.petu.feature.notes.domain.service

import com.example.petu.core.miniapp.BackupContributor
import com.example.petu.core.miniapp.BackupReadContext
import com.example.petu.core.miniapp.BackupWriteContext
import com.example.petu.feature.notes.data.model.Note
import com.example.petu.feature.notes.domain.repository.NotesRepository
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.encodeToJsonElement
import javax.inject.Inject
import javax.inject.Singleton

@Serializable
internal data class NotesBackupPayload(val notes: List<Note>)

/**
 * Notes' participation in `:core:backup` (see docs/super-app/02-data-and-backup.md).
 * Notes never existed in the pre-v2 app, so there's no LegacyV1BackupImporter here -
 * nothing to migrate from. The FTS index (NoteFts) isn't part of the payload; it's
 * rebuilt automatically from Note rows via Room's content-entity triggers on import.
 */
@Singleton
class NotesBackupContributor @Inject constructor(
    private val repository: NotesRepository,
) : BackupContributor {

    override val domain: String = "notes"
    override val version: Int = 1

    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun export(ctx: BackupWriteContext): JsonElement {
        val payload = NotesBackupPayload(notes = repository.getAllNotesSnapshot())
        return json.encodeToJsonElement(payload)
    }

    override suspend fun import(payload: JsonElement, payloadVersion: Int, ctx: BackupReadContext) {
        val decoded = json.decodeFromJsonElement<NotesBackupPayload>(payload)
        repository.replaceAllNotes(decoded.notes)
    }
}
