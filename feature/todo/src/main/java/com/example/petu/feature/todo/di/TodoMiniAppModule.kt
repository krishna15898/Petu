package com.example.petu.feature.todo.di

import com.example.petu.core.miniapp.MiniApp
import com.example.petu.feature.todo.ui.todo.TodoMiniApp
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
abstract class TodoMiniAppModule {

    @Binds
    @IntoSet
    abstract fun bindTodoMiniApp(impl: TodoMiniApp): MiniApp
}
