package com.example.petu.feature.notes.ui.navigation

import kotlinx.serialization.Serializable

@Serializable object NotesHomeRoute

/** null noteId = create a new note. */
@Serializable data class NoteEditorRoute(val noteId: Long? = null)

@Serializable object NotesArchiveRoute
