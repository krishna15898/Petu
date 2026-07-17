package com.example.petu.feature.todo.reminder

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ListenableWorker.Result
import androidx.work.WorkerParameters
import com.example.petu.feature.todo.domain.reminder.ReminderResync
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/**
 * Periodic safety net (WorkerRegistration "todo.reminder-sync" - wired in P6.5's
 * TodoMiniApp): re-derives the next reminder from the DB, in case a scheduled
 * alarm/work item was lost (device reboot, app force-stop) or a task changed without
 * going through the app (backup restore).
 */
@HiltWorker
class TodoReminderSyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val reminderResync: ReminderResync,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        reminderResync()
        return Result.success()
    }
}
