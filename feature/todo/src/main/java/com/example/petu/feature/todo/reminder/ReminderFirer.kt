package com.example.petu.feature.todo.reminder

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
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
            // No permission-request UI exists yet (that's a later phase) - if
            // POST_NOTIFICATIONS isn't granted, just skip showing it rather than crash.
            val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
            if (granted) {
                NotificationManagerCompat.from(context)
                    .notify(taskId.toInt(), TodoNotifications.buildReminderNotification(context, task))
            }
        }
        reminderResync()
    }
}
