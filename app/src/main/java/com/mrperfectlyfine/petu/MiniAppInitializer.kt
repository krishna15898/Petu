package com.mrperfectlyfine.petu

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.content.getSystemService
import androidx.work.WorkManager
import com.mrperfectlyfine.petu.core.backup.AutoBackupScheduler
import com.mrperfectlyfine.petu.core.miniapp.MiniAppRegistry
import com.mrperfectlyfine.petu.core.sharing.domain.NearbySharingRuntime
import com.mrperfectlyfine.petu.feature.nutrition.util.MealPhotoStaging
import com.mrperfectlyfine.petu.feature.nutrition.data.repository.MealPhotoRecovery
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Provider
import javax.inject.Singleton
import java.io.File

/**
 * Initializes registered mini-app channels/workers and cancels retired jobs first.
 */
@Singleton
class MiniAppInitializer @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val miniAppRegistry: MiniAppRegistry,
    private val autoBackupScheduler: AutoBackupScheduler,
    private val nearbySharingRuntime: NearbySharingRuntime,
    private val targetScheduler: com.mrperfectlyfine.petu.feature.nutrition.domain.async.NutritionTargetScheduler,
    private val fitbitDeletion: com.mrperfectlyfine.petu.feature.nutrition.domain.async.GoogleHealthMealDeletionScheduler,
    private val apiKeys: Provider<com.mrperfectlyfine.petu.core.ai.keys.ApiKeyStore>,
    private val mealPhotoRecovery: MealPhotoRecovery,
) {
    suspend fun initialize() {
        MealPhotoStaging.cleanAbandoned(context.cacheDir)
        // Instantiate on the process IO dispatcher to erase old personal build
        // defaults even when this installation only uses local/manual features.
        apiKeys.get()
        // Retired Fitbit grants cannot authorize Google Health. Remove only their old namespace.
        context.deleteSharedPreferences("fitbit_secure_prefs")
        fitbitDeletion.resumePending()
        targetScheduler.resumePending()
        cleanupRetiredFeatures()
        registerNotificationChannels()
        enqueueWorkers()
        nearbySharingRuntime.initialize()
        mealPhotoRecovery.recover()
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
        var removedData = false
        for (name in listOf("todo_database", "notes_database", "investments_database")) {
            val hadFiles = context.databaseList().any { it == name || it.startsWith("$name-") }
            // Also deletes orphan WAL/SHM/journal files when the main file is absent.
            val deleted = context.deleteDatabase(name)
            removedData = removedData || (hadFiles && deleted)
        }
        for (name in listOf("investments.preferences_pb", "investments.preferences_pb.tmp")) {
            val file = File(context.filesDir, "datastore/$name")
            if (file.exists() && file.delete()) removedData = true
        }
        if (removedData) autoBackupScheduler.requestBackup()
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
