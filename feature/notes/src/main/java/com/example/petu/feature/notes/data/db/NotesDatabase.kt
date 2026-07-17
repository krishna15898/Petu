package com.example.petu.feature.notes.data.db

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.example.petu.feature.notes.data.model.Note
import com.example.petu.feature.notes.data.model.NoteFts

@Database(entities = [Note::class, NoteFts::class], version = 1, exportSchema = false)
@TypeConverters(NotesConverters::class)
abstract class NotesDatabase : RoomDatabase() {
    abstract fun noteDao(): NoteDao
}
