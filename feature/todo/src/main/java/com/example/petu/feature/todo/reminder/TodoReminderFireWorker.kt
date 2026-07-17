package com.example.petu.feature.todo.reminder

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.ListenableWorker.Result
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

/** Inexact-scheduling fallback delivery for the single armed reminder (see AndroidReminderScheduler). */
@HiltWorker
class TodoReminderFireWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val reminderFirer: ReminderFirer,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val taskId = inputData.getLong(TodoNotifications.EXTRA_TASK_ID, -1L)
        if (taskId != -1L) reminderFirer.fire(applicationContext, taskId)
        return Result.success()
    }
}
