package com.example.petu.feature.notes.data.repository

import com.example.petu.core.backup.AutoBackupScheduler
import com.example.petu.feature.notes.data.db.NoteDao
import com.example.petu.feature.notes.data.model.Note
import com.example.petu.feature.notes.domain.repository.NotesRepository
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import javax.inject.Inject

class RoomNotesRepositoryImpl @Inject constructor(
    private val noteDao: NoteDao,
    private val autoBackupScheduler: AutoBackupScheduler,
) : NotesRepository {

    override fun getActiveNotes(): Flow<List<Note>> = noteDao.getActive()
    override fun getArchivedNotes(): Flow<List<Note>> = noteDao.getArchived()

    override fun search(rawQuery: String): Flow<List<Note>> {
        val ftsQuery = toFtsPrefixQuery(rawQuery)
        return if (ftsQuery.isBlank()) noteDao.getActive() else noteDao.search(ftsQuery)
    }

    override suspend fun getNoteById(id: Long): Note? = noteDao.getById(id)

    override suspend fun upsertNote(note: Note): Long =
        noteDao.upsert(note.copy(updatedAt = Instant.now())).also { autoBackupScheduler.requestBackup() }

    override suspend fun deleteNote(id: Long) {
        noteDao.deleteById(id)
        autoBackupScheduler.requestBackup()
    }

    override suspend fun setPinned(id: Long, pinned: Boolean) {
        noteDao.setPinned(id, pinned, Instant.now().toEpochMilli())
        autoBackupScheduler.requestBackup()
    }

    override suspend fun setArchived(id: Long, archived: Boolean) {
        noteDao.setArchived(id, archived, Instant.now().toEpochMilli())
        autoBackupScheduler.requestBackup()
    }

    override suspend fun getAllNotesSnapshot(): List<Note> = noteDao.getAll()
    override suspend fun replaceAllNotes(notes: List<Note>) {
        noteDao.replaceAll(notes)
        autoBackupScheduler.requestBackup()
    }

    /** Each whitespace-separated term becomes a prefix match, ANDed together (FTS4 default). */
    private fun toFtsPrefixQuery(rawQuery: String): String =
        rawQuery
            .split(Regex("\\s+"))
            .map { it.filter { c -> c.isLetterOrDigit() } }
            .filter { it.isNotBlank() }
            .joinToString(separator = " ") { "$it*" }
}
