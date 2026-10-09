package com.example.petu.core.backup

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Any contributor can call [requestBackup] as often as it likes (e.g. after every
 * meal save, same as the old scattered `triggerAutoBackup()` calls) - WorkManager's
 * REPLACE policy on a unique work name collapses rapid repeated calls into a single
 * job that actually runs a few seconds later, instead of one backup per call.
 */
@Singleton
class AutoBackupScheduler @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    fun requestBackup() {
        enqueue(explicitRetry = false)
    }

    /** An ordinary data change must not replace a user's queued retry. */
    fun retryBackup() {
        enqueue(explicitRetry = true)
    }

    private fun enqueue(explicitRetry: Boolean) {
        val request = OneTimeWorkRequestBuilder<AutoBackupWorker>()
            .setInputData(workDataOf(AutoBackupWorker.KEY_EXPLICIT_RETRY to explicitRetry))
            .setInitialDelay(DEBOUNCE_DELAY_SECONDS, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            if (explicitRetry) RETRY_WORK_NAME else UNIQUE_WORK_NAME,
            if (explicitRetry) ExistingWorkPolicy.KEEP else ExistingWorkPolicy.REPLACE,
            request,
        )
    }

    private companion object {
        const val UNIQUE_WORK_NAME = "auto_backup"
        const val RETRY_WORK_NAME = "auto_backup_retry"
        const val DEBOUNCE_DELAY_SECONDS = 10L
    }
}
