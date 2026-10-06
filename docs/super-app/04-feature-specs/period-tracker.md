# Feature Spec — Period Tracker (`:feature:period`)

**Status: noted for later, not scheduled with a firm phase number yet.** Added to the
plan (module map, dependency rules) ahead of time so it's a drop-in "mini-app #N" job
when its turn comes, same as todo/notes/finance were. Independent of every other
mini-app (rule 1, `00-overview.md`) — a good candidate to hand to a separate agent to
build in parallel with todo/notes/finance once P4's shell/contract work it depends on
is done; see "Parallelization" in `05-roadmap.md`.

Deliberately v1-simple, designed to grow. Two layers, shipped separately:

## v1 — Cycle logging (the whole scope of the first slice)

- Log period start/end dates; derive cycle length, period length, day-of-cycle.
- Simple calendar view + "day N of cycle" / "period expected in N days" summary.
- Manual symptom tags per day (cramps, mood, flow intensity) from a fixed small list
  — free-text notes optional.
- Dashboard card: current cycle-day + next-period estimate.
- `backupContributor`: domain `period` v1 — cycle entries + symptom logs.
- No AI usage in v1.

## Later slices (not v1, noted so the data model doesn't need reshaping later)

- **Irregular-cycle detection**: flag cycles outside the user's own historical
  variance rather than a fixed "28 days" assumption.
- **Fertility window / "right time" estimates**: ovulation-window prediction from
  logged cycle history (standard calendar-based method first; a smarter model is a
  later, explicitly-flagged decision, not assumed now).
- **Symptom/problem tracking depth**: richer symptom taxonomy, trends over time,
  exportable summary for a doctor visit.
- Whether any of the above ever calls `:core:ai` (e.g. summarizing patterns in plain
  language) is an open question for when that slice actually starts — no
  `LlmTask` planned yet, don't wire one speculatively.

## Data model sketch (`period.db`) — will firm up when the phase starts

```kotlin
@Entity data class CycleEntry(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val startDate: LocalDate,
    val endDate: LocalDate?,          // null while the period is ongoing
)

@Entity data class SymptomLog(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val date: LocalDate,
    val tag: String,                 // fixed small vocabulary in v1
    val note: String?,
)
```

## Screens (sketch)

| Screen | Contents |
|---|---|
| Period home (entry) | Calendar + current cycle-day / next-period estimate, log-today shortcut |
| Cycle history | List of past cycles, lengths, simple stats |
| Symptom log | History-first screen with **Log symptom** action; logging/editing happens in a modal with multi-select symptoms + optional note |
| Period settings | Average cycle/period length overrides, reminder toggle |

Current interaction rules from device feedback:
- Period detail screens live inside the shell scaffold, so they must not add a second
  system-bar top inset. Keep the title close to the normal Petu detail-screen top.
- Symptom logging is an explicit draft/commit flow. **Log symptom** opens the editor
  modal; calendar/top-bar log actions open that modal directly for the chosen date.
  Dropdown selections update an in-memory multi-select list only. No symptom or note
  is persisted until the user taps **Save**, which commits the selected tags and note
  together. Dismissing/cancelling the modal writes nothing.
- Period-history rows use human-readable dates: `d MMM` for the current year and
  `d MMM yyyy` for other years, not raw ISO `yyyy-MM-dd`.
- Primary actions use the shared theme-tinted `PetuPillButton`; secondary actions
  use the shared tinted outlined variant rather than bespoke white pills.

## MiniApp wiring (sketch)

- `requiredPermissions`: none in v1 (no notifications yet; a period-reminder
  notification would be a later slice, reusing whatever `ReminderScheduler`
  abstraction todo establishes — don't build a second one).
- Sensitive-data note: this is the most personal data category in the app after
  finance. No special handling beyond what already applies (on-device only, excluded
  from nothing extra) is planned, but worth a deliberate look when this phase starts
  rather than assuming nutrition's defaults are automatically fine.
