package com.example.petu.feature.notes.domain.repository

import com.example.petu.feature.notes.data.model.Note
import kotlinx.coroutines.flow.Flow

interface NotesRepository {
    fun getActiveNotes(): Flow<List<Note>>
    fun getArchivedNotes(): Flow<List<Note>>

    /** [rawQuery] is the user's raw search text - the repository builds the FTS prefix expression. */
    fun search(rawQuery: String): Flow<List<Note>>

    suspend fun getNoteById(id: Long): Note?
    suspend fun upsertNote(note: Note): Long
    suspend fun deleteNote(id: Long)
    suspend fun setPinned(id: Long, pinned: Boolean)
    suspend fun setArchived(id: Long, archived: Boolean)

    /** Unfiltered snapshot (including archived) - used by backup export. */
    suspend fun getAllNotesSnapshot(): List<Note>

    /** Used by backup import to restore a full snapshot. */
    suspend fun replaceAllNotes(notes: List<Note>)
}
