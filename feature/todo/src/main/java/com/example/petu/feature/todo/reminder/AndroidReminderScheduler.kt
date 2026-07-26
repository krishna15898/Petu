package com.example.petu.feature.todo.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.getSystemService
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.example.petu.feature.todo.domain.reminder.ReminderScheduler
import com.example.petu.feature.todo.domain.reminder.UpcomingReminder
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Duration
import java.time.Instant
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AndroidReminderScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context,
) : ReminderScheduler {

    private val alarmManager by lazy { context.getSystemService<AlarmManager>() }

    override fun scheduleNext(reminder: UpcomingReminder) {
        cancelScheduled()
        if (canScheduleExact()) {
            alarmManager?.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                reminder.at.toEpochMilli(),
                firePendingIntent(reminder.taskId),
            )
        } else {
            val delayMs = Duration.between(Instant.now(), reminder.at).toMillis().coerceAtLeast(0)
            WorkManager.getInstance(context).enqueueUniqueWork(
                FIRE_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<TodoReminderFireWorker>()
                    .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                    .setInputData(workDataOf(TodoNotifications.EXTRA_TASK_ID to reminder.taskId))
                    .build(),
            )
        }
    }

    override fun cancelScheduled() {
        // The fire PendingIntent's identity (for AlarmManager.cancel matching) is its
        // action + component + request code - extras (the taskId) don't factor in, so
        // this cancels whichever reminder is currently armed without needing to know
        // its taskId.
        alarmManager?.cancel(firePendingIntent(NO_TASK_ID))
        WorkManager.getInstance(context).cancelUniqueWork(FIRE_WORK_NAME)
    }

    private fun canScheduleExact(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager?.canScheduleExactAlarms() == true

    private fun firePendingIntent(taskId: Long): PendingIntent {
        val intent = Intent(context, TodoReminderReceiver::class.java).apply {
            action = TodoReminderReceiver.ACTION_FIRE
            putExtra(TodoNotifications.EXTRA_TASK_ID, taskId)
        }
        return PendingIntent.getBroadcast(
            context,
            FIRE_REQUEST_CODE,
            intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    private companion object {
        const val FIRE_WORK_NAME = "todo_reminder_fire"
        const val FIRE_REQUEST_CODE = 1001
        const val NO_TASK_ID = -1L
    }
}
