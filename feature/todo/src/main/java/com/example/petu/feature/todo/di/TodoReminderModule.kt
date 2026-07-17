package com.example.petu.feature.todo.di

import com.example.petu.feature.todo.domain.reminder.ReminderScheduler
import com.example.petu.feature.todo.reminder.AndroidReminderScheduler
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class TodoReminderModule {

    @Binds
    @Singleton
    abstract fun bindReminderScheduler(impl: AndroidReminderScheduler): ReminderScheduler
}
