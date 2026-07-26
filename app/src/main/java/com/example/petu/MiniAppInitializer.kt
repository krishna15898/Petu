package com.example.petu

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import androidx.core.content.getSystemService
import androidx.work.WorkManager
import com.example.petu.core.miniapp.MiniAppRegistry
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reads every registered MiniApp's notificationChannels/workers at startup and acts
 * on them - the shell-side consumer of the contract fields :core:miniapp added in
 * P6.1. Harmless no-op with today's MiniApp set (none populate these fields yet);
 * starts doing real work the moment any MiniApp does (:feature:todo's TodoMiniApp,
 * in P6.5).
 */
@Singleton
class MiniAppInitializer @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val miniAppRegistry: MiniAppRegistry,
) {
    fun initialize() {
        registerNotificationChannels()
        enqueueWorkers()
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
