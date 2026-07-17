package com.example.petu.feature.todo.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.example.petu.feature.todo.domain.reminder.ReminderResync
import com.example.petu.feature.todo.domain.reminder.ReminderScheduler
import com.example.petu.feature.todo.domain.reminder.UpcomingReminder
import com.example.petu.feature.todo.domain.repository.TodoRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.temporal.ChronoUnit
import javax.inject.Inject

/**
 * Handles both: (1) the exact-alarm firing (ACTION_FIRE), and (2) taps on the
 * reminder notification's own actions (ACTION_DONE / ACTION_SNOOZE).
 */
@AndroidEntryPoint
class TodoReminderReceiver : BroadcastReceiver() {

    @Inject lateinit var repository: TodoRepository
    @Inject lateinit var scheduler: ReminderScheduler
    @Inject lateinit var reminderFirer: ReminderFirer
    @Inject lateinit var reminderResync: ReminderResync

    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getLongExtra(TodoNotifications.EXTRA_TASK_ID, -1L)
        val action = intent.action
        if (taskId == -1L || action == null) return

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                when (action) {
                    ACTION_FIRE -> reminderFirer.fire(context, taskId)
                    TodoNotifications.ACTION_DONE -> {
                        NotificationManagerCompat.from(context).cancel(taskId.toInt())
                        repository.completeTask(taskId)
                        reminderResync()
                    }
                    TodoNotifications.ACTION_SNOOZE -> {
                        NotificationManagerCompat.from(context).cancel(taskId.toInt())
                        // One-off override: fires in exactly 1h regardless of other
                        // tasks' reminders. A later resync (next edit, or the periodic
                        // sync worker) can supersede it if something else is sooner.
                        scheduler.scheduleNext(UpcomingReminder(taskId, Instant.now().plus(1, ChronoUnit.HOURS)))
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_FIRE = "com.example.petu.feature.todo.action.FIRE"
    }
}
