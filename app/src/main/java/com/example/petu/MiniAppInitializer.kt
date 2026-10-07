package com.example.petu

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.content.getSystemService
import androidx.work.WorkManager
import com.example.petu.core.miniapp.MiniAppRegistry
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Initializes registered mini-app channels/workers and cancels retired jobs first.
 */
@Singleton
class MiniAppInitializer @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val miniAppRegistry: MiniAppRegistry,
) {
    fun initialize() {
        cleanupRetiredFeatures()
        registerNotificationChannels()
        enqueueWorkers()
    }

    /** Upgrade cleanup only: no retired feature classes or databases are loaded. */
    private fun cleanupRetiredFeatures() {
        val workManager = WorkManager.getInstance(context)
        listOf("todo.reminder-sync", "todo_reminder_fire", "investments.fd-accrual")
            .forEach { workManager.cancelUniqueWork(it) }
        val alarmIntent = Intent("com.example.petu.feature.todo.action.FIRE")
            .setClassName(context, "com.example.petu.feature.todo.reminder.TodoReminderReceiver")
        PendingIntent.getBroadcast(context, 1001, alarmIntent, PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)?.let {
            context.getSystemService<AlarmManager>()?.cancel(it)
            it.cancel()
        }
        context.getSystemService<NotificationManager>()?.let { manager ->
            manager.activeNotifications.filter { it.notification.channelId == "todo.reminders" }
                .forEach { manager.cancel(it.tag, it.id) }
            manager.deleteNotificationChannel("todo.reminders")
        }
    }

    private fun registerNotificationChannels() {
        val manager = context.getSystemService<NotificationManager>() ?: return
        miniAppRegistry.apps.flatMap { it.notificationChannels }.forEach { spec ->
            manager.createNotificationChannel(
                NotificationChannel(spec.id, spec.name, spec.importance).apply {
                    spec.description?.let { description = it }
                }
            )
        }
    }

    private fun enqueueWorkers() {
        val workManager = WorkManager.getInstance(context)
        miniAppRegistry.apps.flatMap { it.workers }.forEach { registration ->
            workManager.enqueueUniquePeriodicWork(registration.uniqueName, registration.policy, registration.request())
        }
    }
}
