package com.example.petu.feature.notes.di

import android.content.Context
import com.example.petu.core.database.buildPetuDatabase
import com.example.petu.feature.notes.data.db.NoteDao
import com.example.petu.feature.notes.data.db.NotesDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object NotesDatabaseModule {

    @Provides
    @Singleton
    fun provideNotesDatabase(@ApplicationContext context: Context): NotesDatabase =
        context.buildPetuDatabase(name = "notes_database")

    @Provides
    @Singleton
    fun provideNoteDao(db: NotesDatabase): NoteDao = db.noteDao()
}
