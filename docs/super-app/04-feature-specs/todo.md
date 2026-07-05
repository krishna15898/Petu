# Feature Spec — Todo (`:feature:todo`)

Deliberately the **first new mini-app built** (roadmap P5): it's the simplest, so it
proves the mini-app contract cheaply, and it forces the shared notification +
WorkManager infrastructure into existence for finance to reuse.

## Data model (`todo.db`)

```kotlin
@Entity data class TaskList(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val name: String, val order: Int, val isArchived: Boolean,
)

@Entity data class Task(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val listId: Long,
    val title: String, val notes: String?,
    val dueAt: Instant?, val isAllDay: Boolean,
    val priority: Priority,                  // NONE, LOW, MEDIUM, HIGH
    val recurrence: Recurrence?,             // see below
    val reminderOffsetMin: Int?,             // reminder = dueAt - offset
    val completedAt: Instant?,
    val createdAt: Instant, val updatedAt: Instant,
)
```

**Recurrence** is a small RRULE subset, stored as a serialized value class —
`DAILY`, `WEEKLY(days)`, `MONTHLY(dayOfMonth)`, `YEARLY`, each with optional
`interval`. Materialize-on-complete semantics: completing a recurring task stamps
`completedAt` and inserts the next occurrence (simple, no infinite-series table).

## Reminders

- `todo.reminder-sync` worker (via `WorkerRegistration`) plus recomputation on any
  task edit: the next upcoming reminder is scheduled with
  `AlarmManager.setExactAndAllowWhileIdle` when the `SCHEDULE_EXACT_ALARM` special
  access is granted, else a WorkManager one-shot (inexact, ±15 min) — the
  scheduling strategy lives behind one `ReminderScheduler` interface.
- Notification channel `todo.reminders`; actions: **Done**, **Snooze 1h** (handled
  by a `BroadcastReceiver` in the feature). Tap deep-links to
  `petu://todo/task/{id}`.
- Reboot resilience: reminders are re-derived from the DB by the periodic worker
  (no `BOOT_COMPLETED` receiver needed in v1).

## Screens

| Screen | Contents |
|---|---|
| Todo home (entry) | "Today" view: overdue + due-today + no-date, grouped; quick-add field; list switcher |
| List view | Tasks of one list, complete/uncomplete swipe, reorder |
| Task editor | Title, notes, list, due date/time pickers (from `:core:designsystem`), priority, recurrence, reminder |
| Todo settings | Default list, default reminder offset |

Dashboard card: "N due today, M overdue" + top 3 titles; tap → todo home.

## MiniApp wiring

- `requiredPermissions`: `POST_NOTIFICATIONS`; special access `SCHEDULE_EXACT_ALARM`
  (optional — degrade to inexact).
- `backupContributor`: domain `todo` v1 — lists + tasks.
- No AI usage in v1 (a later "natural-language quick add" could become an
  `LlmTask("todo.parse_quick_add")` — noted, not planned).
