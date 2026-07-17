package com.example.petu.feature.todo.di

import com.example.petu.feature.todo.data.repository.RoomTodoRepositoryImpl
import com.example.petu.feature.todo.domain.repository.TodoRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class TodoRepositoryModule {

    @Binds
    @Singleton
    abstract fun bindTodoRepository(
        roomTodoRepositoryImpl: RoomTodoRepositoryImpl
    ): TodoRepository
}
