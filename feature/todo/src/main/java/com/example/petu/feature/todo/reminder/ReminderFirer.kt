package com.example.petu.feature.todo.reminder

import android.content.Context
import androidx.core.app.NotificationManagerCompat
import com.example.petu.feature.todo.domain.reminder.ReminderResync
import com.example.petu.feature.todo.domain.repository.TodoRepository
import javax.inject.Inject

/** Shared by both delivery paths: the exact-alarm receiver and the inexact WorkManager fallback. */
class ReminderFirer @Inject constructor(
    private val repository: TodoRepository,
    private val reminderResync: ReminderResync,
) {
    suspend fun fire(context: Context, taskId: Long) {
        repository.getTaskById(taskId)?.let { task ->
            NotificationManagerCompat.from(context)
                .notify(taskId.toInt(), TodoNotifications.buildReminderNotification(context, task))
        }
        reminderResync()
    }
}
