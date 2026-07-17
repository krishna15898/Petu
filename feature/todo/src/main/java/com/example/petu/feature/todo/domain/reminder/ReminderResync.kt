package com.example.petu.feature.todo.domain.reminder

import com.example.petu.feature.todo.domain.repository.TodoRepository
import javax.inject.Inject

/**
 * Recomputes the single next-upcoming reminder and (re)arms [ReminderScheduler] for
 * it. Called after any task edit/completion and periodically (todo.reminder-sync
 * worker) as a safety net for lost alarms/work items (reboot, force-stop) or
 * out-of-app changes (backup restore).
 */
class ReminderResync @Inject constructor(
    private val repository: TodoRepository,
    private val scheduler: ReminderScheduler,
) {
    suspend operator fun invoke() {
        val next = repository.findNextReminder()
        if (next != null) scheduler.scheduleNext(next) else scheduler.cancelScheduled()
    }
}
