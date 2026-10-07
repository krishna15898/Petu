package com.example.petu

import android.app.AlarmManager
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.work.Configuration
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.example.petu.core.miniapp.MiniAppRegistry
import java.util.concurrent.TimeUnit
import java.util.concurrent.Executors
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29], manifest = Config.NONE, application = Application::class)
class RetiredFeatureCleanupTest {
    class PlaceholderWorker(context: Context, params: WorkerParameters) : Worker(context, params) {
        override fun doWork() = Result.success()
    }

    @Test fun upgradeCancelsRetiredWorkAndAlarmWhileRetainedWorkAndChannelsRemain() {
        val context = RuntimeEnvironment.getApplication()
        val executor = Executors.newFixedThreadPool(2)
        try {
            WorkManager.initialize(context, Configuration.Builder()
                .setExecutor(executor).setTaskExecutor(executor).build())
            val workManager = WorkManager.getInstance(context)
            val names = listOf("todo.reminder-sync", "todo_reminder_fire", "investments.fd-accrual", "nutrition.analysis.keep")
            val requests = names.associateWith { name ->
                OneTimeWorkRequestBuilder<PlaceholderWorker>().setInitialDelay(1, TimeUnit.DAYS).build().also {
                    workManager.enqueueUniqueWork(name, ExistingWorkPolicy.KEEP, it).result.get(5, TimeUnit.SECONDS)
                }
            }
            val intent = Intent("com.example.petu.feature.todo.action.FIRE")
                .setClassName(context, "com.example.petu.feature.todo.reminder.TodoReminderReceiver")
            val alarm = PendingIntent.getBroadcast(context, 1001, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            context.getSystemService(AlarmManager::class.java).setExact(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + 60_000, alarm)
            val notifications = context.getSystemService(NotificationManager::class.java)
            notifications.createNotificationChannel(NotificationChannel("todo.reminders", "Old reminders", NotificationManager.IMPORTANCE_DEFAULT))
            notifications.createNotificationChannel(NotificationChannel("nutrition.analysis", "Meal analysis", NotificationManager.IMPORTANCE_DEFAULT))

            MiniAppInitializer(context, MiniAppRegistry(emptySet())).initialize()

            for (name in names.take(3)) assertEquals(WorkInfo.State.CANCELLED,
                workManager.getWorkInfoById(requests.getValue(name).id).get(5, TimeUnit.SECONDS)?.state)
            assertEquals(WorkInfo.State.ENQUEUED, workManager.getWorkInfoById(requests.getValue(names.last()).id).get(5, TimeUnit.SECONDS)?.state)
            assertNull(PendingIntent.getBroadcast(context, 1001, intent, PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE))
            assertNull(notifications.getNotificationChannel("todo.reminders"))
            assertNotNull(notifications.getNotificationChannel("nutrition.analysis"))
        } finally { executor.shutdownNow() }
    }
}
