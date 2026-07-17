package com.example.petu.feature.todo.ui.navigation

import kotlinx.serialization.Serializable

@Serializable object TodoHomeRoute

@Serializable data class TodoListRoute(val listId: Long)
