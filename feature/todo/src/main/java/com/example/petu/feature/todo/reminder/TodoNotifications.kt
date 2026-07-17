package com.example.petu.feature.todo.reminder

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import com.example.petu.feature.todo.data.model.Task

object TodoNotifications {
    const val CHANNEL_ID = "todo.reminders"
    const val CHANNEL_NAME = "Task reminders"
    const val CHANNEL_IMPORTANCE = NotificationManager.IMPORTANCE_HIGH

    const val ACTION_DONE = "com.example.petu.feature.todo.action.DONE"
    const val ACTION_SNOOZE = "com.example.petu.feature.todo.action.SNOOZE"
    const val EXTRA_TASK_ID = "task_id"

    fun buildReminderNotification(context: Context, task: Task): Notification {
        val contentIntent = PendingIntent.getActivity(
            context,
            task.id.toInt(),
            Intent(Intent.ACTION_VIEW, Uri.parse("petu://todo/task/${task.id}")),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentTitle(task.title)
            .setContentText(task.notes)
            .setSmallIcon(android.R.drawable.ic_dialog_info) // placeholder - real icon lands with P6.5's UI
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .addAction(0, "Done", actionPendingIntent(context, ACTION_DONE, task.id))
            .addAction(0, "Snooze 1h", actionPendingIntent(context, ACTION_SNOOZE, task.id))
            .build()
    }

    private fun actionPendingIntent(context: Context, action: String, taskId: Long): PendingIntent {
        val intent = Intent(context, TodoReminderReceiver::class.java).apply {
            this.action = action
            putExtra(EXTRA_TASK_ID, taskId)
        }
        return PendingIntent.getBroadcast(
            context,
            "$action$taskId".hashCode(),
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
