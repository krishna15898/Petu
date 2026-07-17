# Super-App Progress Tracker

Living document — update this whenever a phase or PR lands. See `05-roadmap.md` for
what each phase means and `00-overview.md` for the overall architecture.

**Current phase:** P7 (`:feature:notes`) is next. P6 (`:feature:todo`) is code-complete
(P6.1–P6.8). P5 (Backup v2) is also code-complete (P5.1–P5.3). Both are still pending
on-device verification (see "In progress" below).

**Autonomous run in progress** (user-authorized): merging on CI-green without the
on-device-test gate, and moving phase-to-phase without pausing for confirmation, per
the exception noted in `AGENTS.md`'s "Working the roadmap" section. Anything that
would normally block on a human on-device pass is still called out here and in each
PR description — it's just not blocking the merge during this run.

## Completed

| # | What | PR(s) |
|---|---|---|
| — | Architecture planning docs (`00-overview.md` … `05-roadmap.md`, ADRs, feature specs) | #6 |
| P0 | Build foundations: `build-logic/` convention plugins, version catalog, CI (lint/test/assembleDebug) | #7 |
| P1 | Core extraction: `:core:common` (`AppResult`/`AppError`, dispatchers), `:core:designsystem` (`PetuTheme`), `:core:ui` (`PetuViewModel` MVI base) | #8 |
| — | CI: downloadable debug APK published on every merge to main | #9 |
| — | Dashboard + first pass of the shared design system, from the Figma-exported design | #10 |
| — | CI: preview APKs on PR pushes, stable debug signing key (in-place updates), PR screenshot rendering (screenshot part later reverted — see below) | #11 |
| P2 | Infra cores: `:core:network` (Ktor factory), `:core:datastore` (DataStoreFactory), `:core:security` (KeyVault), `:core:database` (Room builder helper) | #12 |
| P3.1 | `:core:ai` module skeleton: provider SPI (Gemini/OpenAI/Anthropic/OpenAI-compat/Local), `ModelCatalog`, `LlmRouter`/`LlmService` — additive, unused by app | #13 |
| P3.2 | Nutrition cut over to `LlmService`; deleted `AnalyzerFactory` and the old per-provider analyzer classes; fixed the model-id-mismatch bug; added Settings → AI Provider Keys screen | #14 |
| — | UI redesign: Bento-style dashboard/screens applied app-wide (design-system components: `PetuTopBar`, `PetuListRow`, `PetuOutlineCard`, etc.) | #15 |
| P4.1 | `:core:miniapp` contract module (`MiniApp`, `MiniAppManifest`, `MiniAppRegistry`) — additive, unused by app | #16 |
| P4.2 | Type-safe navigation (ADR-007): `@Serializable` routes replacing `ScreenRoutes.kt` string routes + URL-encoded-JSON args | #17 |
| P4.3 | `NutritionMiniApp` wired through the contract; dashboard/settings hub become registry-driven for nutrition (Finance/Todo/Notes stay as static shell placeholders — not real MiniApps yet) | #18 |
| — | Docs: `PROGRESS.md` tracker + `AGENTS.md` conventions (this file and its root/docs siblings) | #19 |
| P4.4 | Fitbit extraction into `:core:integrations:fitbit`: feature-agnostic API (`FitbitFoodLogEntry`), switched OAuth to Authorization Code + PKCE (dropped client secret), fixed `SavedMealsViewModel`'s bypass-and-lost-id bug, `lifecycleScope` for startup token refresh | #20 |
| P4.5 | Physical module move: nutrition's domain/data/ui code relocated from `:app` into `:feature:nutrition` (`AutoBackupService`/`AppBackup`/`ExportImport*` moved along with it — see PR description for why); `:app` is now shell-only per `00-overview.md`'s module table | #22 |
| — | Docs: P4 wrap-up, `AGENTS.md` conventions (docs+code together, keep pushing to an open phase PR, proactively note standing preferences here) | #23 |
| P5.1 | `:core:backup` contract + engine: `BackupContributor`/`BackupWriteContext`/`BackupReadContext`/`LegacyV1BackupImporter` added to `:core:miniapp` (see the note in `01-mini-app-contract.md` for why not `:core:backup`), plus `MiniApp.backupContributor`. New `:core:backup` module holds `BackupEngine` (zip export/import, legacy-v1 bare-JSON auto-detection, per-domain file-path scoping) | #23 |
| P5.2 | `NutritionBackupContributor`: covers meals, saved meals (new — v1 never had these), meal images (new), and profile prefs (new); recognizes legacy v1 `AppBackup` JSON via `LegacyV1BackupImporter`. Added `MealLogger.replaceAllSavedMeals`/`SavedMealDao.replaceAll` (saved meals never had bulk-replace before). Wired as `NutritionMiniApp.backupContributor`. Still not called from anywhere — `BackupEngine` has no caller yet (that's P5.3) | #24 |
| — | CI speedup: `lintDebug`+`testDebugUnitTest` combined into one `./gradlew` invocation that runs on every push; `assembleDebug` (+ the GitHub Release publish) now only runs on push to `main`, not on every PR push — nothing installs a PR-only debug build, so no reason to pay the packaging cost until merge; `org.gradle.parallel`/`org.gradle.caching` turned on (previously off/commented out). The "Lint" step alone was 4m26s of a ~5m50s total run — see PR for the before/after | #25 |
| P5.3 | Wired `BackupEngine` into the shell: Settings > Backup & Restore screen (zip export/import, `.zip`/SAF document picker), `ShellBackupContributor` (theme + AI-model settings, picks up legacy v1's `userModelSelection`), `BackupContributorRegistry` (Hilt multibinding gathering every MiniApp's contributor plus the shell's own), WorkManager-backed `AutoBackupScheduler`/`AutoBackupWorker` replacing the old fire-and-forget `triggerAutoBackup()` calls, `AutoBackupPreferences` (`:core:backup`-owned, same physical DataStore keys as before — "don't move bytes, move access"). Deleted the old ad hoc `AutoBackupService`/`AppBackup`/`ExportImportScreen`/`ExportImportViewModel`, and the now-dead `selectedModelId`/auto-backup fields on nutrition's `UserPreferencesRepository`. **Not yet confirmed on-device** (merged without a device pass — see "In progress" below). | #26 |
| — | Docs: `LEARNINGS.md` (SDLC/workflow-improvement changelog, distinct from this tracker and `AGENTS.md`), plus an `AGENTS.md` instruction to keep it updated automatically going forward | #27 |
| P6.1 | `:core:miniapp` contract additions: `WorkerRegistration`/`PermissionSpec`/`SpecialAccess`/`ChannelSpec` + `MiniApp.workers`/`requiredPermissions`/`notificationChannels` — additive, unused by app (mirrors P4.1/P5.1's pattern; the doc in `01-mini-app-contract.md` already specified this shape, no deviation) | #28 |
| P6.2 | New `:feature:todo` module (data layer only, no UI yet): `TaskList`/`Task` entities, `Priority` enum, `Recurrence` sealed class (Daily/Weekly/Monthly/Yearly RRULE subset, with materialize-on-complete `nextOccurrenceAfter`), Room `TodoDatabase`/DAOs/converters, `TodoRepository` + Room impl, Hilt wiring. `:core:common`/`:core:designsystem`/`:core:miniapp` deliberately not added yet — nothing in this slice uses them | #29 |
| P6.3 | Todo reminders: `ReminderScheduler` (exact `AlarmManager.setExactAndAllowWhileIdle` when available, else an inexact WorkManager one-shot — one interface, callers don't know which), `ReminderResync` (recomputes the single next-upcoming reminder across all tasks and (re)arms the scheduler), `TodoReminderReceiver` (`@AndroidEntryPoint`, handles the exact-alarm fire plus notification Done/Snooze-1h actions), `TodoReminderFireWorker`/`TodoReminderSyncWorker` (`@HiltWorker`), `todo.reminders` notification channel. Still not wired to a `MiniApp` — no `TodoMiniApp` exists yet, so nothing actually schedules the periodic sync worker or registers the channel; that's P6.4/P6.5 | #30 |
| P6.4 | Shell `MiniAppInitializer`: reads every registered `MiniApp`'s `notificationChannels`/`workers` at startup and acts on them (`NotificationManager.createNotificationChannel`, `WorkManager.enqueueUniquePeriodicWork`) — the shell-side consumer of P6.1's contract fields, general plumbing, not todo-specific. Called from `App.onCreate()` (`App` didn't override `onCreate()` before; now field-injects `MiniAppInitializer` the same way it already does `HiltWorkerFactory`). Verified harmless with today's empty `MiniApp` set — `NutritionMiniApp` populates neither field, so this is a no-op until `TodoMiniApp` exists (P6.5) | #31 |
| P6.5 | `TodoMiniApp` (full `MiniApp` impl: manifest, `workers` = `todo.reminder-sync` every 30min, `requiredPermissions` = `POST_NOTIFICATIONS` + `SCHEDULE_EXACT_ALARM`, `notificationChannels` = `todo.reminders`, `backupContributor` still null) + one screen: Todo home ("Today" view — overdue/due-today/no-date grouped, quick-add, list switcher chips), `TodoHomeViewModel` (`PetuViewModel`, bootstraps a default "My Tasks" list on first launch), `TodoDashboardCard`/`TodoDashboardViewModel`. Wired the shell's dashboard card slot and the Apps-grid/dashboard "Todo" tiles to the real `TodoMiniApp` (mirrors exactly how Nutrition's slot already worked — `AppNavHost.kt`/`DashboardScreen.kt`/`AppsScreen.kt` touched, same one-time wiring nutrition needed in #18, not a violation of "new mini-apps touch zero shell files"). Deleted the static placeholder `TodoBentoCard`. This is where P6.1/P6.3/P6.4 actually get consumed for the first time. List view and Task editor screens are separate follow-up slices (P6.6+), not attempted here. **Needs an on-device pass**: first real UI + live WorkManager worker registration + permission declarations landing together — none of this (reminders actually firing, exact-alarm vs inexact fallback, notification channel appearing in system settings) can be verified by CI | #32 |
| P6.6 | Todo list view: `TodoListScreen`/`TodoListViewModel` show one list's open tasks (complete-toggle, same row style as home). No reorder — `Task` has no `order` field and the spec's "reorder" mention isn't worth a speculative schema addition for a screen that's still this early; revisit if it's actually needed. New `TodoListRoute(listId)`; Todo home's list-switcher chips get a "View full list" button that navigates there. Task editor screen (create/edit with due date/time, priority, recurrence, reminder offset) turned out big enough (date/time pickers, a 4-variant recurrence picker) to warrant its own PR rather than bundling both screens here — split per judgment call, not attempted in this PR | #33 |
| P6.7 | Task editor: `TodoEditorScreen`/`TodoEditorViewModel`, one screen for both create and edit (`TodoEditorRoute(taskId: Long? = null)` — null means create). Title/notes, list picker, due date+time (`DatePicker`/`DatePickerDialog` mirrors the existing pattern in `feature/nutrition/.../AnalysisScreen.kt`; there was no `TimePicker` precedent anywhere in the app, so a minimal `TimePicker`-in-`AlertDialog` wrapper was built the same way), priority (`FilterChip` row over the 4 `Priority` values), recurrence (type chips + the minimal per-variant fields — weekly day toggles, monthly day-of-month; deliberately no interval UI, keeping v1 to "every N" = 1), reminder offset (a handful of common presets, not every possible lead time). Delete lives on the ViewModel (`onDeleteClicked`), reusing the same `NavigateBack` effect as save, rather than routing it through `TodoMiniApp` — it already has `TodoRepository` injected, no reason to plumb it further out. Wired: `TodoHomeScreen`/`TodoListScreen` task rows are now tappable (`PetuListRow.onClick`) and both screens gained a "New task" button in their top bar. **Needs an on-device pass**: same reasons as #32, plus this is the first screen combining both date and time pickers and the full recurrence/reminder field set | #34 |
| P6.8 | `TodoBackupContributor` (domain `todo`, version 1, no `LegacyV1BackupImporter` — todo never existed pre-v2): exports/imports `TaskList`+`Task` as one JSON payload. Added `@Serializable` directly to the `Task`/`TaskList` Room entities (mirrors nutrition's `LoggedMeal` pattern of one class serving both Room and kotlinx.serialization), plus a small `InstantSerializer` (epoch millis) since `java.time.Instant` has no built-in `KSerializer` — same reasoning as P6.2's `DayOfWeekSerializer`. Added unfiltered `getAll`/`replaceAll` to both DAOs (backup needs archived lists and completed tasks too, not just the active/open queries the UI uses) and matching `TodoRepository` snapshot/replace methods. Wired as `TodoMiniApp.backupContributor` (was `null`). Picked up automatically by `BackupContributorRegistry` — no shell wiring needed, same as nutrition's contributor. **P6 (`:feature:todo`) is now code-complete.** Needs an on-device backup export → wipe → import round-trip pass, same as P5's flag below | (this PR) |

**P4 is done.** Confirmed on-device: Fitbit connect/log works post-PKCE-switch (#20's device-test flag cleared); the earlier "crash on Connect to Fitbit" report turned out to be an IDE/emulator debugger-attach hang, not a code bug.

**Dropped/reverted along the way:**
- Compose Preview screenshot-in-CI (part of #11's follow-up) — the `com.android.compose.screenshot` plugin (alpha) never produced output against pinned AGP; reverted, kept the preview-APK infra.
- React Native migration path (PRs #1–4, `docs/migration/`) — explored and shelved; this project is native Kotlin/Compose (locked decision #1 in `00-overview.md`).

## In progress

- **On-device verification owed for P5 and P6**: neither phase's device-only behavior has been confirmed on a real device yet (this run merges on CI-green without that gate — see the banner above). Needs a pass covering:
  - P5 (Backup v2): WorkManager auto-backup actually fires and writes to the chosen SAF folder, the folder picker/override toggle behave correctly, and a manual export → wipe → import round-trip restores equivalent state (nutrition data, saved meals + images, theme, AI settings).
  - P6 (`:feature:todo`, #32/#34/this PR): reminders actually firing (exact-alarm vs inexact WorkManager fallback), the `todo.reminders` notification channel appearing in system settings, date/time/recurrence save-reload round-trip in the editor, and the todo domain surviving a backup export → wipe → import round-trip.
  Once confirmed, fold the result into this file the same way P4's device-test confirmation was recorded above.

## Remaining

- **P7 — `:feature:notes`** (up next)
- **P8 — Local LLM engine**: MediaPipe on-device inference, `ModelManager`, Settings > AI local-model UI.
- **P9 — `:feature:finance`**: ledger (9a), ingestion/categorization (9b), investments (9c).
- **P10 — Hardening**: identity rename (`com.petu.*`), Room migrations (drop `fallbackToDestructiveMigration`), release build config (minify, signing), CI coverage across all modules. **This is where standard production rigor (strict lint, full test coverage, security review) actually gets applied — deliberately deferred until here; see `AGENTS.md`.**
- **P11 — `:feature:period`** (cycle tracking, newly noted in the plan — see `04-feature-specs/period-tracker.md`): v1 is cycle/symptom logging only; fertility-window and irregular-cycle detection are later slices, not yet scoped. No hard blocker beyond P4 — a good candidate to parallelize alongside P6/P7/P9 (see "Parallelization" in `05-roadmap.md`).

## Release checklist (rough — refine when P10 starts)

- [ ] All P0–P9 phases landed and smoke-tested on-device
- [ ] Backup v2 round-trip verified (export → wipe → import → equivalent state)
- [ ] Identity rename executed (data migration path proven first)
- [ ] Release build: minify + resource shrinking + real signing config (not the shared debug key)
- [ ] Store listing assets, privacy policy (needed given AI/Fitbit/finance data handling)
- [ ] Play Store review pass (target API level, permissions justification, data-safety form)
