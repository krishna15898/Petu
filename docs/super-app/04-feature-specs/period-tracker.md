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

## Screen interactions

Current interaction rules from device feedback:
- Period home keeps **Log period** and **Log symptom** above the calendar so logging
  is easy to find with larger text and longer months. The shared themed actions wrap
  when needed. **Log symptom** opens today's editor directly; history and settings
  retain their header shortcuts. Calendar dates still open the existing day actions.
- Period detail screens live inside the shell scaffold, so they must not add a second
  system-bar top inset. Keep the title close to the normal Petu detail-screen top.
- **Log symptom** opens a modal with date selection, a multi-select dropdown,
  removable selected-symptom chips and an optional note. Tags and note remain a
  draft until **Save** commits the entire day atomically; cancelling or dismissing
  leaves existing logs unchanged. History stays below the button and tapping a
  history day edits that day's saved selection. The calendar's **Log symptom**
  action opens this same modal directly for the selected day. Successful saves
  close the editor, request automatic backup and retain the saved note in history.
- The main Settings page links to the separate Period settings route, where the
  cycle/period-length fields are edited.
- Period-history rows use human-readable dates: `d MMM` for the current year and
  `d MMM yyyy` for other years, not raw ISO `yyyy-MM-dd`.
- Primary actions use the shared theme-tinted `PetuPillButton`; secondary actions
  use the shared tinted outlined variant rather than bespoke white pills.


## Scope

Product proposals and future analytics belong in the Notion project, not this spec.
