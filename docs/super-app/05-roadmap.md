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
`ModelSelectionScreen`); enum-label + JSON-repair output strategies (still open —
see `03-shared-infra.md`'s Layer 2).
**Exit:** a downloaded Gemma model answers `nutrition.analyze_text` and a synthetic
categorization task fully offline (airplane-mode smoke test).
**Risk:** device memory/perf variance — the catalog's 1B default keeps the floor
low; inference behind its own dispatcher with a watchdog timeout.

## P9 — `:feature:finance` (three slices)

- **P9a — Ledger:** `finance.db` entities, manual entry, accounts, transactions
  list + edit, dashboard card, month/category summaries. No ingestion yet.
- **P9b — Ingestion + parsing + categorization:** notification listener source
  (the only source - see ADR-009), template bank + fixtures, LLM extraction +
  categorization tasks (runs against whichever model is selected app-wide - see
  ADR-003's 2026-07-26 update), review queue, rules editor.
- **P9c — Investments:** superseded — split out to its own phase, P12, as a fully
  independent mini-app rather than a `:feature:finance` slice (ADR-010).

**Exit:** the owner's real device parses live transaction messages into categorized
spend with everything on-device; review queue catches the remainder.
**Risk:** message-format variance — the review-queue-to-template loop is the
mitigation; fixtures grow with every resolution.

## P10 — Hardening

**Scope:**
- **Identity rename** (decision #6): packages to `com.petu.*`, namespace +
  applicationId unified (final id confirmed with the owner first). Data path for the
  owner's device: v2 zip export → install renamed build → import. Only after P5's
  round-trip test has proven itself.
- Room: `exportSchema = true` everywhere (**done** — wired centrally in
  `petu.room`'s KSP `room.schemaLocation` arg, schema JSON committed under each
  module's `schemas/`), migration tests, drop `fallbackToDestructiveMigration()`
  (**not yet** — nutrition's DB entered this repo's history already at version 5
  with no schema-diff trail, so there's no evidence yet of whether real installed
  devices are on a matching schema; removing the flag blind would trade today's
  silent-data-loss risk for a hard launch crash, not obviously an improvement —
  needs verifying against a real device before it comes off).
- Release config: minify + resource shrinking + signing config (**done** — release
  build type now runs R8 with resource shrinking, signed with the same committed
  debug keystore used for the debug build type since this app is sideloaded
  directly, not Play-published, so there's no separate release identity to manage
  yet; verified `:app:assembleRelease` succeeds, two `-dontwarn` rules needed for
  Tink/slf4j's optional-dependency references — see `proguard-rules.pro`. CI still
  only builds/publishes the debug variant, so this doesn't change what gets
  shipped yet — it's unexercised on a real device until CI is deliberately pointed
  at `assembleRelease`, which needs its own on-device confidence pass first);
  baseline profile nice-to-have.
- CI additions: per-module unit tests (**more added** — `CycleCalculatorTest`/
  `RecurrenceTest` (`:feature:period`/`:feature:todo`), `PkceGeneratorTest`
  (`:core:integrations:fitbit`, RFC 7636 known-answer test), `NoteTest`
  (`:feature:notes`), `CurrencyFormatTest` (`:feature:finance`), `LlmRouterTest`
  (`:core:ai`, the router/privacy-gate table tests this section itself calls
  out) — every module with meaningfully-testable pure logic now has a suite;
  what's left (providers, DTOs, DAOs) is thinner/more coupled to Ktor or Room
  and lower-value to unit test in isolation), contract tests (**done** —
  `MiniAppRegistry`'s own invariants; testing the real Hilt-provided app set
  needs an instrumented test, out of scope for JVM-only CI), backup round-trip
  (**done** — `BackupEngineRoundTripTest`, `:core:backup`), lint on all modules
  (already runs — `lintDebug` at the root aggregates every module's lint task,
  not just `:app`'s).

**Exit:** installable release build under the final id with data migrated; CI covers
every module.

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

## Verification strategy (applies to every phase)

- **Unit:** parsing pipeline fixtures (finance), router/privacy-gate table tests,
  backup round-trips, recurrence math (todo), FTS queries (notes).
- **Contract:** `:core:miniapp` invariants against every registered app.
- **Instrumented (small set):** Room migrations per DB; one nav smoke test that
  walks every `manifest.entryRoute`.
- **Manual smoke per phase:** capture→analyze→save on a real device, plus the
  phase's new surface.
