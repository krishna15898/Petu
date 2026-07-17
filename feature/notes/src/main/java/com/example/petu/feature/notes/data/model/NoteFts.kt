package com.example.petu.feature.notes.data.model

import androidx.room.Entity
import androidx.room.Fts4

/** FTS4 index over [Note], synced automatically since it uses `contentEntity`. */
@Entity(tableName = "notes_fts")
@Fts4(contentEntity = Note::class)
data class NoteFts(val title: String, val body: String)
