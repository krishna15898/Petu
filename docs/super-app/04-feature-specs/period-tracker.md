# Feature Spec — Period (`:feature:period`)

## Current behavior

Period owns cycle entries, symptom logs, calendar projections, history and settings.
It has no feature-module dependencies and no AI task. Data remains local and its
backup contributor exports cycles, symptoms and settings. Optional reminder behavior
must respect notification permission without gating entry or logging.

## Persistence and calculations

Cycle entries carry start and optional end dates. Symptom tags and optional notes
are stored per day; draft edits commit atomically only on Save. Cycle/period length
settings support overrides. Estimates are descriptive, not a medical guarantee.
Use the exported Room schema and domain model as the source of field definitions.

Cycle and period-length overrides must be positive whole numbers. Invalid values
from older stored data do not drive estimates or logging defaults. Calendar day
expansion is limited to the visible month, including for long historical periods.
New logs and edits reject a start date already used by another period, with a
message in the open editor; the existing records and the selected date remain
intact. Editing a record while retaining its own start date is valid. Older backup
records remain restorable without deleting duplicate historical rows.
New period start dates must be today or earlier, enforced by the shared picker
and persistence. Existing future-dated rows survive restore and can be corrected
in history. Summaries and estimates use periods that have already started; when
only future rows exist, they describe the saved future date instead of claiming
that no periods were logged.

## Screen interactions

Current interaction rules from device feedback:
- The calendar is the sole creation entry point. Tapping a date opens its
  **Log period** / **Edit period** and **Log symptom** actions. Home, cycle history
  and symptom history have no separate creation buttons; history rows remain
  editable and deletable. History and settings retain their header shortcuts.
- A new period starts with the configured or history-based period length. The
  start and end dates are editable with the shared date picker. The start must be
  today or earlier and the end cannot precede it. Moving the start preserves the
  current draft duration, including a manually changed end. Save commits both
  endpoints; Cancel leaves the existing period unchanged. Open history edits and
  their date drafts survive rotation and process recreation.
- Period detail screens live inside the shell scaffold, so they must not add a second
  system-bar top inset. Keep the title close to the normal Petu detail-screen top.
- **Log symptom** opens a modal with date selection, a multi-select dropdown,
  removable selected-symptom chips and an optional note. Tags and note remain a
  draft until **Save** commits the entire day atomically; cancelling or dismissing
  leaves existing logs unchanged. Tapping a
  history day edits that day's saved selection. The calendar's **Log symptom**
  action opens this same modal directly for the selected day. Successful saves
  close the editor, request automatic backup and retain the saved note in history.
  An open symptom draft retains its date, selected tags and note after process
  recreation. Cancel, dismissal, date switching and successful Save clear that draft.
- The main Settings page links to the separate Period settings route, where the
  cycle/period-length fields are edited.
- Period and symptom-history rows use human-readable dates: `d MMM` for the current year and
  `d MMM yyyy` for other years, not raw ISO `yyyy-MM-dd`.
- Home and dashboard summaries distinguish a future, today's and overdue period
  estimate. Settings saves preserve an unsaved edit in the other length field.
- Primary actions use the shared theme-tinted `PetuPillButton`; secondary actions
  use the shared tinted outlined variant rather than bespoke white pills.


## Scope

Product proposals and future analytics belong in the Notion project, not this spec.
