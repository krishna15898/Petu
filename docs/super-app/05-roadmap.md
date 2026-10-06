# Roadmap — Strangler-Fig Phases

Ground rules:

- **The app builds, installs, and passes its checks at the end of every phase.**
  Each phase is one PR (or a small stack) on `claude/super-app-refactor-arch-gp34ek`.
- Upgraded installs keep their data at every step (nutrition DB file name and the
  legacy `settings` DataStore are never moved — see `02-data-and-backup.md`).
- Behavior changes and refactors never share a phase: P0–P4 are behavior-preserving
  for nutrition; new capability arrives only in P5+.

| Phase | Title | Depends on |
|---|---|---|
| P0 | Build foundations + CI | — |
| P1 | Core extraction (common, designsystem, ui) | P0 |
| P2 | Infra cores (network, datastore, security, database) | P1 |
| P3 | `:core:ai` — provider SPI, tasks, catalog, key vault | P2 |
| P4 | Shell + contract + carve out `:feature:nutrition` (+ fitbit core) | P3 |
| P5 | Backup v2 | P4 |
| P6 | `:feature:todo` | P4 |
| P7 | `:feature:notes` | P4 |
| P8 | Local LLM engine (`LocalLlmProvider` + `ModelManager`) | P3 |
| P9 | `:feature:finance` (three slices) | P4, P8 |
| P10 | Hardening: rename, migrations, PKCE, release config | P5 (backup round-trip) |
| P11 | `:feature:period` — cycle tracking (see `04-feature-specs/period-tracker.md`) | P4 |
| P12 | `:feature:investments` — net worth tracking (see `04-feature-specs/investments.md`, ADR-010) | P4 |

P6/P7/P8/P11/P12 are parallelizable after P4; P9 needs P8. Unlike P9, P12 needs no
`:core:ai` (its ingestion is fully deterministic - see ADR-010).

### Parallelization

Every `:feature:*` phase (P6, P7, P9, P11) only ever depends on `:core:*` modules
that already exist by P4 (P9's finance also needs P8's local-LLM engine) — never on
each other (rule 1, `00-overview.md`). Once P4 and P5 are done, there's nothing
structurally stopping P6/P7/P9/P11 from being built at the same time by separate
agents/sessions instead of one after another: each one is its own Gradle module, its
own PR stack, touches no shared file except one `include(...)` line in
`settings.gradle.kts` and one `implementation(project(...))` line in
`app/build.gradle.kts` to register it. Two real risks to manage if doing this: (1)
those two one-line registrations landing as near-simultaneous PRs will conflict —
whoever merges second just rebases past a two-line diff; (2) a shared `:core:*`
module still under active change (e.g. `:core:backup` mid-P5.3) is not yet a stable
foundation for a parallel feature phase to build on top of — confirm the `:core:*`
dependencies a phase needs are actually finished (see `PROGRESS.md`) before handing
it to a separate agent.

---

## P0 — Build foundations + CI

**Scope:** `build-logic/` convention plugins (`petu.android.library`,
`petu.android.feature`, `petu.compose`, `petu.hilt`, `petu.room`); migrate hardcoded
dependency versions in `app/build.gradle.kts` into `libs.versions.toml`; GitHub
Actions workflow (`assembleDebug` + `testDebugUnitTest` + `lint` on PR).
**Exit:** `:app` builds via convention plugins; CI green on the PR.
**Risk:** AGP/KSP version friction — pin what's in the catalog today (AGP 8.12.3,
Kotlin 2.0.0), upgrade later, separately.

## P1 — Core extraction: `:core:common`, `:core:designsystem`, `:core:ui`

**Scope:** create the three modules; move `ui/theme/*`; introduce `AppResult`/
`AppError` + dispatcher qualifiers; introduce `PetuViewModel`; delete dead
`BaseViewModel`/`UiState`/`ResultWrapper`. Rebase 2–3 ViewModels (Theme, Log,
SavedMeals) onto `PetuViewModel` to prove the pattern; remaining VMs migrate
opportunistically in P4.
**Exit:** app behavior unchanged; theme comes from `:core:designsystem`.

## P2 — Infra cores: `:core:network`, `:core:datastore`, `:core:security`, `:core:database`

**Scope:** single Ktor client factory (three ad-hoc clients in `NetworkModule`
become configurations of it); `DataStoreFactory` + legacy-`settings` wrapper;
`KeyVault` generalizing the Fitbit `EncryptedSharedPreferences`; Room builder helper.
**Exit:** app behavior unchanged; `NetworkModule`/`DataStoreModule`/`SecurityModule`
in `:app` reduced to thin bridges (deleted fully in P4).

## P3 — `:core:ai`

**Scope:** provider SPI + `LlmRequest/Response`; port Gemini and OpenAI providers
(with native structured output); add Anthropic + OpenAI-compatible providers;
`ModelCatalog` (fixing the id mismatches); `LlmRouter` + `AiSettings`
(seeded from legacy `selected_model_id`); `LlmService`; key vault entries + a new
Settings > AI screen (provider keys, default model, per-task overrides). Nutrition
ViewModels switch from `AnalyzerFactory` to the four `nutrition.*` tasks; prompts
move to `NutritionPrompts`; `compute_targets` gets its real schema.
`LocalLlmProvider` ships as a stub returning `LocalModelUnavailable` (UI hides
local models until P8).
**Exit:** all AI flows work through `LlmService` on all three online providers;
`AnalyzerFactory` and analyzer impls deleted.
**Risk (highest of the refactor):** silent behavior drift in analysis quality —
mitigate with a golden-file test comparing old/new prompt payloads per provider,
and manual smoke of capture→analyze on each provider.

## P4 — Shell + contract + `:feature:nutrition` + `:core:integrations:fitbit`

**Scope:** `:core:miniapp` (contract + registry + contract tests);
type-safe navigation; `:app` becomes shell-only (dashboard home with app grid,
settings hub, `MiniAppInitializer`); move nutrition per the move map
(`04-feature-specs/nutrition.md`); extract fitbit core (incl. PKCE fix and the
`SavedMealsViewModel` service fix). Largest mechanical phase — land as a short PR
stack: (a) contract + shell with nutrition still in `:app`, (b) fitbit extraction,
(c) nutrition module move.
**Exit:** the "add mini-app #5" checklist (`00-overview.md`) is literally true;
nutrition is a registered `MiniApp`; upgraded installs keep all data.

## P5 — Backup v2

**Scope:** `:core:backup` engine (zip envelope, contributor contract, SAF flows,
WorkManager auto-backup, legacy v1 import); nutrition contributor with images +
saved meals + profile; shell contributor.
**Exit:** round-trip test green (export → wipe → import → equivalent state,
including images); v1 JSON backups import correctly.

## P6 — `:feature:todo`

**Scope:** per `04-feature-specs/todo.md`, plus first use of shared notifications,
`ReminderScheduler`, and contract-driven workers/permissions.
**Exit:** todo fully usable; its addition touched zero shell files (the proof of P4).

## P7 — `:feature:notes`

**Scope:** per `04-feature-specs/notes.md` (FTS, markdown viewer).
**Exit:** notes usable; FTS search verified; backup contributor round-trips.

## P8 — Local LLM engine

**Scope:** local-inference runtime dependency (uncommenting history's intent —
landed as `litertlm-android`/LiteRT-LM, not MediaPipe `tasks-genai`; see
ADR-004's 2026-07-25 update for why); `LocalLlmProvider` real implementation
(done); `ModelManager` (WorkManager download, SHA-256 verify, delete, state flow
— done); Settings > AI local-model management UI (done, folded into the existing
`ModelSelectionScreen`); fail-fast local JSON decoding + task capability checks
(**done in #99**); resumable/range downloads + free-space checks (**done in #99**).
**Exit:** a downloaded catalog model answers `nutrition.analyze_text` and a
synthetic categorization task fully offline (airplane-mode smoke test).
**Risk:** device memory/perf variance — the catalog's 1B default keeps the floor
low; inference behind its own dispatcher with a watchdog timeout.

## P9 — `:feature:finance` (three slices)

- **P9a — Ledger:** `finance.db` entities, manual entry, accounts, transactions
  list + edit, dashboard card, month/category summaries. No ingestion yet.
- **P9b — Ingestion + parsing + categorization:** notification listener source
  (the only source - see ADR-009), template bank + fixtures, selected-model title +
  categorization tasks (ADR-003's 2026-10-06 update), review queue, rules editor.
- **P9c — Investments:** superseded — split out to its own phase, P12, as a fully
  independent mini-app rather than a `:feature:finance` slice (ADR-010).

**Exit:** the owner's real device parses live transaction messages into categorized
spend; durable ledger/capture data stays on-device, while optional AI request text
follows the user's selected provider.
**Risk:** message-format variance — the review-queue-to-template loop is the
mitigation; fixtures grow with every resolution.

## P10 — Hardening

**Status after PR #99:** almost all repository-side hardening is implemented; the
remaining blockers are explicit owner/device/toolchain follow-ups, not missing
scaffolding.

**Done:**
- Room schema export everywhere, Finance/Investments migration regression coverage,
  and reconstructed Nutrition v1→v5 migrations; Nutrition's destructive fallback is
  removed.
- Backup round-trip tests plus hostile-input bounds/path/version validation and
  password-encrypted manual/automatic backup files with legacy plaintext import.
- R8/resource shrinking and release-signing configuration.
- PR CI verifies the synthetic merge result, module boundaries, lint, unit tests,
  debug APK and unsigned release candidate. A merge promotes/signs the verified
  candidate when the final Git tree matches; mismatch/direct-main pushes run a full
  verification rebuild. CI run number supplies monotonic Android version codes and
  continuous builds are GitHub prereleases.
- Registry-driven shell composition, executable feature/core dependency rules,
  lifecycle-aware Compose Flow collection, repository hygiene/docs, Dependabot,
  local-model resume/storage checks, and AI capability/fail-fast tests.

**Intentionally deferred / externally blocked:**
- **Identity rename:** unify namespace/applicationId into the final `com.petu.*`
  tree only after the owner chooses the final id; do not invent it.
- **Physical acceptance:** nearby encrypted sharing/foreground service, local
  LiteRT-LM inference, OAuth/navigation and signed release update need real-device
  smoke tests.
- **AGP built-in Kotlin/new DSL:** PR #99 does not mix this migration into app
  hardening. The current AGP 9 opt-outs remain temporary and must be removed before
  AGP 10.
- **Owner-deferred audit policy:** build-baked AI provider credentials remain
  intentionally unchanged. Finance routing was explicitly revisited on 2026-10-06;
  see ADR-003 and root `AGENTS.md`.

**Exit:** installable release build under the final id with device acceptance
complete and AGP's temporary Kotlin/DSL opt-outs retired.

## P11 — `:feature:period`

**Scope:** per `04-feature-specs/period-tracker.md`'s v1 slice (cycle logging,
symptom tags, calendar view, dashboard card) — not the later fertility-window/
irregular-cycle slices noted in that spec for whenever they're actually scoped.
**Exit:** period tracking fully usable; its addition touched zero shell files (same
proof as P6); backup contributor round-trips.
**Note:** not yet firmly ordered relative to P6/P7/P9 — see "Parallelization" above.
Whichever of P6/P7/P9/P11 is picked up first, this one has no hard blocker beyond P4.

---

## P12 — `:feature:investments`

**Scope:** per `04-feature-specs/investments.md` — `Instrument`/`Liability`/
`ValuationSnapshot` schema and repository (PR1), manual add/edit/list UI + dashboard
card + backup contributor (PR2), FD-accrual worker (PR3), deterministic parsing
pipeline (PR4), own notification-listener ingestion (PR5), pending-matches +
Sources screens (PR6).
**Exit:** net worth (assets minus liabilities) tracked with FD values accruing
automatically and bank/liability balances plus mutual-fund/stock purchases captured
from notifications the same way Spends already does; anything ambiguous surfaces in
a pending-matches list rather than being guessed or requiring fully manual entry.
**Risk:** message-format variance for the AMC/broker/credit-card template bank,
same risk class as P9b - mitigated the same way (real redacted sample messages
before finalizing templates, narrow/high-precision matching, a pending-matches
queue as the fallback for anything not confidently parsed).
**Note:** originally scoped as P9c inside `:feature:finance`; split into its own
phase per ADR-010 after the owner chose full module independence over the
lower-cost same-module alternative.

## P13 — Welcome tour & per-mini-app onboarding

**Scope:** deferred product work; do not mix into the repo-hardening PR.

- One first-run Petu welcome tour explaining the shell, local-first data model,
  backup/recovery, Settings, and what the surfaced mini-apps are for.
- A separate first-open tour owned by each mini-app, focused only on that feature's
  concepts/workflow (for example Nutrition capture/analyze/save, Spends automatic
  capture/review/sharing, Period logging/calendar/predictions).
- Completion state is per tour, not one global boolean: dismissing the app tour must
  not suppress a mini-app's own first-open explanation.
- Tours are skippable, concise, and available to replay from Settings/Help later.
  "Reset onboarding" should clear only onboarding state, never feature data.
- Hidden/disabled mini-apps do not surface onboarding until they become visible/open.
- Keep onboarding copy/configuration close to the owning feature; the shell may own
  the generic tour host/persistence contract if real reuse justifies it.

**Exit:** a fresh install can reach Home with a clear mental model of Petu, and the
first entry into every surfaced mini-app explains its main workflow without blocking
normal use.

**Status:** noted 2026-09-20 at owner request; intentionally deferred until after
the current hardening/device-verification work.

## P14 — Spends weekly aggregation

**Scope:** deferred UI option; the current Spends home stays monthly-only.

- Keep the existing weekly range capability dormant so it does not need to be
  rediscovered or rebuilt from scratch.
- Reintroduce Week/Month selection only when this phase is picked up, with a layout
  that keeps the month total and category drill-down visually clear on a phone.
- Preserve the same previous/next-period browsing semantics and category filtering
  when weekly aggregation returns.

**Exit:** users can deliberately switch between monthly and weekly aggregation
without crowding or wrapping the Spends summary controls.

**Status:** noted 2026-09-20 from device UI feedback; intentionally deferred.

## P15 — Durable background local-AI jobs

**Scope:** activated after real-device Qwen testing confirmed text inference is useful
but too slow to block interactive screens.

- Persist local-AI job input/status/result so work survives leaving the screen or app.
- Run with foreground WorkManager as Android requires; UI observes persisted progress
  instead of holding a screen coroutine open.
- **Implemented first slice:** Nutrition text/voice meal analysis and Finance
  title/category enrichment. A pending meal/transaction is visible immediately,
  completion updates that same row, and a notification summarizes the result.
- Pin the exact downloaded local model and an opaque job-generation id when queuing.
  Workers re-check that generation before writes so restore/retry/replacement cannot
  accept a stale result; unique work names include the generation as well.
- Finance queues this worker only when the selected task resolves to a downloaded
  local model. Background/restored work stays pinned to that local model; selected
  online models do not enter this worker path.
- Serialize LiteRT-LM generations across feature workers; the cached engine is not a
  concurrency boundary by itself.
- Keep image analysis synchronous/unsupported for local text models until a real local
  vision model is deliberately added and tested. Favourite meals bypass AI entirely.
- **Still deferred:** backgrounding Nutrition target calculation; it was in the broad
  P15 sketch but was not part of the owner's text/voice-meal + Finance request.

**Exit for this slice:** a slow local model can finish Nutrition text/voice and
Finance enrichment after the initiating screen/app backgrounds, with recoverable
state, backup/restore coverage, stale-worker protection, and no silent provider
switch.

**Status:** implementation in progress on the 2026-09-22 async-local-AI branch;
physical-device/process-death verification and a real Android build remain required.

---

## Verification strategy (applies to every phase)

- **Unit/JVM:** parsing pipeline fixtures (finance), AI routing/capability/failure
  tests, backup round-trips + malicious-archive cases, recurrence math, pure feature
  logic and download sizing.
- **Contract:** `:core:miniapp` invariants against every registered app.
- **Android-backed JVM / instrumented:** Room migrations for every DB transition
  that has historical state; keep a small real-device/navigation smoke rather than
  default-template instrumentation. Finance/Investments/Nutrition migration paths
  have Robolectric coverage in #97/#99.
- **Manual smoke per phase:** capture→analyze→save on a real device, plus the
  phase's new surface.
