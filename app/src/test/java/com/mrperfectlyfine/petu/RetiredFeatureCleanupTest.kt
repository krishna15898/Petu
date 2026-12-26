package com.mrperfectlyfine.petu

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
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import com.mrperfectlyfine.petu.core.miniapp.MiniAppRegistry
import com.mrperfectlyfine.petu.core.backup.AutoBackupScheduler
import java.io.File
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.kotlin.mock
import org.mockito.kotlin.times
import org.mockito.kotlin.verify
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
        val executor = SynchronousExecutor()
        try {
            // Real WorkManager/database behavior, with deterministic test scheduling.
            WorkManagerTestInitHelper.initializeTestWorkManager(context, Configuration.Builder()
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

            val retiredNames = listOf("todo_database", "notes_database", "investments_database")
            val retainedNames = listOf("finance_database", "period_database", "petu_database")
            for (name in retiredNames + retainedNames) {
                context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use {
                    it.execSQL("CREATE TABLE records (value TEXT)")
                    it.execSQL("INSERT INTO records VALUES ('saved')")
                }
            }
            val retiredFiles = retiredNames.flatMap { name ->
                listOf("", "-wal", "-shm", "-journal").map { suffix -> context.getDatabasePath(name + suffix) }
            }
            retiredFiles.filterNot(File::exists).forEach { it.writeText("old sidecar") }
            // Cleanup must also remove sidecars after an interrupted main-file deletion.
            assertTrue(context.getDatabasePath("notes_database").delete())
            val consent = File(context.filesDir, "datastore/investments.preferences_pb")
            consent.parentFile!!.mkdirs()
            consent.writeText("retired consent")
            val scratch = File(consent.path + ".tmp").apply { writeText("interrupted write") }
            val retainedPreferences = listOf("settings", "ai", "profile", "finance", "period").map {
                File(consent.parentFile, "$it.preferences_pb").apply { writeText("retained preference") }
            }
            val backups = mock<AutoBackupScheduler>()
            val initializer = MiniAppInitializer(context, MiniAppRegistry(emptySet()), backups, mock(), mock(), mock(), mock(), mock())
            kotlinx.coroutines.runBlocking { initializer.initialize() }

            for (name in names.take(3)) assertEquals(WorkInfo.State.CANCELLED,
                workManager.getWorkInfoById(requests.getValue(name).id).get(5, TimeUnit.SECONDS)?.state)
            assertEquals(WorkInfo.State.ENQUEUED, workManager.getWorkInfoById(requests.getValue(names.last()).id).get(5, TimeUnit.SECONDS)?.state)
            assertNull(PendingIntent.getBroadcast(context, 1001, intent, PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE))
            assertNull(notifications.getNotificationChannel("todo.reminders"))
            assertNotNull(notifications.getNotificationChannel("nutrition.analysis"))
            retiredFiles.forEach { assertFalse("Retired file remains: ${it.name}", it.exists()) }
            assertFalse(consent.exists())
            assertFalse(scratch.exists())
            retainedPreferences.forEach { assertEquals("retained preference", it.readText()) }
            for (name in retainedNames) context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { db ->
                db.rawQuery("SELECT value FROM records", null).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals("saved", cursor.getString(0))
                }
            }
            kotlinx.coroutines.runBlocking { initializer.initialize() }
            verify(backups, times(1)).requestBackup()
        } finally { WorkManagerTestInitHelper.closeWorkDatabase() }
    }
}
