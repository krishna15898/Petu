package com.example.petu.feature.notes.di

import com.example.petu.feature.notes.data.repository.RoomNotesRepositoryImpl
import com.example.petu.feature.notes.domain.repository.NotesRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class NotesRepositoryModule {

    @Binds
    @Singleton
    abstract fun bindNotesRepository(
        roomNotesRepositoryImpl: RoomNotesRepositoryImpl
    ): NotesRepository
}
