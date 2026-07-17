package com.example.petu.feature.todo.ui.navigation

import kotlinx.serialization.Serializable

@Serializable object TodoHomeRoute

@Serializable data class TodoListRoute(val listId: Long)

/** null taskId = create a new task. */
@Serializable data class TodoEditorRoute(val taskId: Long? = null)
