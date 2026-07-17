package com.example.petu.feature.todo.di

import android.content.Context
import com.example.petu.core.database.buildPetuDatabase
import com.example.petu.feature.todo.data.db.TaskDao
import com.example.petu.feature.todo.data.db.TaskListDao
import com.example.petu.feature.todo.data.db.TodoDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object TodoDatabaseModule {

    @Provides
    @Singleton
    fun provideTodoDatabase(@ApplicationContext context: Context): TodoDatabase =
        context.buildPetuDatabase(name = "todo_database")

    @Provides
    @Singleton
    fun provideTaskListDao(db: TodoDatabase): TaskListDao = db.taskListDao()

    @Provides
    @Singleton
    fun provideTaskDao(db: TodoDatabase): TaskDao = db.taskDao()
}
