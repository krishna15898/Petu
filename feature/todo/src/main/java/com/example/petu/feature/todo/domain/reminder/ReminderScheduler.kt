package com.example.petu.feature.todo.domain.reminder

/**
 * Arms exactly one outstanding reminder at a time (the next upcoming one across all
 * tasks - see docs/super-app/04-feature-specs/todo.md). Uses
 * `AlarmManager.setExactAndAllowWhileIdle` when exact-alarm scheduling is available,
 * else falls back to an inexact WorkManager one-shot (±15 min) - callers don't need
 * to know which.
 */
interface ReminderScheduler {
    fun scheduleNext(reminder: UpcomingReminder)
    fun cancelScheduled()
}
