# Plan the Petu Super-App Refactor (planning only — no implementation)

> Paste this whole document as the prompt for a fresh planning session.

## Mission

I want to transform Petu from a single-purpose nutrition tracker into a modular
**super app**: one Android app that hosts multiple mini-apps behind a shared shell,
built so that adding a future mini-app is cheap and mechanical. Your job in this
session is to produce a complete, in-depth architecture and implementation plan.
Do not write feature code yet. Work on branch `claude/super-app-refactor-arch-gp34ek`.

## Target product

The super app launches into a shell (home/launcher) that gives access to:

1. **Nutrition** — the existing app's functionality, carried over with no behavior
   change: photo/text meal capture, AI analysis, daily log, saved meals, targets,
   Fitbit sync, backup.
2. **Finance** — spend analysis from SMS data: ingest bank/card transaction SMS,
   parse amount/merchant/account, categorize spends, show monthly/category
   dashboards. Also track savings and investments — bank balances, fixed deposits,
   mutual funds, stocks — with a net-worth-over-time view. Entries can come from
   parsed SMS or manual input.
3. **Todo** — tasks with due dates, reminders (notifications), recurring tasks,
   simple lists/priorities.
4. **Notes** — quick capture, markdown or rich text, search, pinning.

**Extensibility is the core requirement:** adding mini-app #5 later should mean
creating one new module and registering it — not editing the shell, navigation,
backup, and settings in five scattered places.

## Current state (verify by exploring, but here is the map)

Single Gradle module `:app`, Kotlin + Jetpack Compose, Hilt DI, package
`com.example.petu`, organized as:

- `core/` — Hilt DI modules (`core/di/`), shared models (`core/model/NutritionData.kt`
  etc.), utils (`core/util/ResultWrapper.kt`, `PermissionUtils.kt`, `Constants.kt`)
- `domain/` — repository interfaces (`NutritionAnalyzer`, `MealLogger`,
  `NutritionTargetRepository`, `UserPreferencesRepository`, ...) and
  `domain/factory/AnalyzerFactory.kt` selecting between AI engines
- `data/` — Room (`data/local/db/AppDatabase.kt` + DAOs), DataStore preferences,
  remote DTOs/APIs for Gemini and OpenAI, `repository_impl/` classes, backup model
  (`data/local/model/AppBackup.kt`)
- `ui/` — per-screen feature packages (`analysis`, `capture`, `log`, `saved_meals`,
  `settings`, `fitbit`, `home`), shared bits in `ui/common/` (`BaseViewModel`,
  `UiState`) and `ui/theme/`, navigation in `ui/navigation/AppNavHost.kt` +
  `ScreenRoutes.kt`

Also present: `docs/migration/` contains a **React Native migration study**
(Phase 0, never implemented). **Confirm with me first whether that direction is
dead.** Default assumption: it is — stay native Kotlin/Compose, since SMS access
is Android-only anyway and the codebase is 100% Kotlin.

## What the plan must cover, in depth

### 1. Module architecture & code organization
- Propose a Gradle multi-module layout (e.g. `:app` shell, `:core:*` shared
  modules, `:feature:*` per mini-app) with explicit dependency rules: feature
  modules never depend on each other; they communicate only through core contracts.
- Decide what earns its own core module (design system, database infra, networking,
  AI/LLM infra, permissions, common utils) and what stays local to a feature.
- Whether/where an `api`/`impl` split per feature is worth it at this repo's size.
- Convention plugins (`build-logic/`) so new modules don't copy-paste build config.
- Package naming scheme and whether to rename `com.example.petu`.

### 2. The mini-app contract (the extensibility core)
- Define exactly what a "mini-app" is in code: a registration interface exposing
  id, display name, icon, entry route, its navigation graph, an optional home-screen
  dashboard card/widget, an optional settings section, its backup contributor, its
  database contribution, required permissions, and any background workers.
- Show a concrete Kotlin interface sketch and how Hilt multibindings
  (`@IntoSet`) make registration additive.
- Spell out the "add a new mini-app" checklist that must hold true when the
  refactor is done (create module, implement contract, add one line to settings.gradle —
  nothing else).

### 3. Navigation & app shell
- Shell UX: launcher grid vs bottom navigation vs drawer — recommend one for 4+
  mini-apps.
- Nested per-feature nav graphs composed into one NavHost; type-safe routes;
  deep links (e.g. notification → specific todo).
- How the existing `AppNavHost`/`ScreenRoutes` refactor into this.

### 4. Data & persistence strategy
- Single Room database with per-feature tables vs one database per feature —
  analyze migration burden, backup implications, cross-feature isolation; recommend.
- Per-feature DataStore vs shared preferences infra.
- Generalize the existing JSON backup (`AppBackup`) into a per-mini-app backup
  contributor contract so export/import automatically covers new mini-apps, and
  stays compatible with existing nutrition backups.
- Encryption at rest for financial data (SMS-derived transactions, balances) —
  needed or not, and how.

### 5. Low-level reusability patterns
- What gets extracted into a shared design system module: `ui/theme`, `ui/common`
  components, list items, empty states, confirmation dialogs, date pickers.
- Standardize the ViewModel pattern: what `BaseViewModel`/`UiState` become, one
  blessed unidirectional-data-flow shape all mini-apps follow.
- Error/result handling: evolve `ResultWrapper` into the single result type used
  across features.
- Generalize the AI stack: `AnalyzerFactory` + Gemini/OpenAI/local clients are
  nutrition-flavored today, but Finance (SMS parsing fallback, categorization)
  and Notes (summarization, future) want LLM access too — design a shared
  LLM-service core module with per-feature prompt/schema layers.
- Shared date/time, currency, and formatting utilities.

### 6. Cross-cutting concerns
- Permissions: SMS read (`READ_SMS`/receiver) is a sensitive permission with Play
  Store policy implications — plan the compliant approach (and the fallback if
  distribution is sideload-only).
- Background work: WorkManager usage for SMS ingestion, reminders, Fitbit sync —
  one shared scheduling pattern.
- Notifications: channels per mini-app, one shared infra.
- Settings screen aggregation across mini-apps; theming stays global.
- Privacy stance: everything on-device by default? What, if anything, leaves the
  device (LLM calls!) — make this explicit per mini-app.

### 7. Per-mini-app functional design
For each of the four mini-apps: screens and flows, data model (entities/DAOs),
domain interfaces, and which shared infra it consumes. Finance needs the most
depth: SMS ingestion mechanism (inbox scan + broadcast receiver), parsing strategy
(deterministic regex templates per bank first, LLM fallback for unmatched),
dedupe, category taxonomy, account/instrument modeling for bank vs FD vs mutual
fund vs stock, and how corrections/manual edits are stored. Nutrition's design
is a pure move-and-rewire: map every existing file to its new module.

### 8. Refactor sequencing
- A strangler-fig, PR-sized phase plan where the app builds and ships at the end
  of every phase: extract core modules → carve nutrition into `:feature:nutrition`
  (no behavior change) → build shell + mini-app registry → add Todo (simplest,
  proves the contract) → Notes → Finance (biggest).
- For each phase: scope, exit criteria, and what could go wrong.

### 9. Testing & quality gates
- Contract tests for the mini-app registration API and backup contributors.
- Per-module unit tests, what deserves instrumentation tests, CI setup if none
  exists.

### 10. Deliverables
Write the plan as documents under `docs/super-app/`:
- `00-overview.md` — vision, module diagram (mermaid), dependency rules
- `01-mini-app-contract.md` — the contract with Kotlin sketches
- `02-data-and-backup.md`, `03-shared-infra.md` — decisions from sections 4–6
- `04-feature-specs/` — one file per mini-app
- `05-roadmap.md` — the phased plan
- `adr/` — one ADR per major decision (modularization, DB strategy, SMS parsing,
  LLM infra, navigation shell)
Commit and push these to `claude/super-app-refactor-arch-gp34ek`.

## Decisions to confirm with me BEFORE finalizing (use AskUserQuestion)
1. Native Kotlin/Compose confirmed, React Native study abandoned?
2. Single shared Room DB vs per-feature DBs — after you present the tradeoff.
3. SMS parsing: on-device deterministic parsing with LLM fallback OK, or must
   financial data never reach an LLM API?
4. Distribution target (Play Store vs personal/sideload) — this changes the SMS
   permission strategy.
5. Rename `com.example.petu` package/applicationId now or later?
6. Does Fitbit stay a nutrition-internal concern, or become a shared
   "integrations" capability?

## Process
1. Explore the codebase thoroughly first; verify the map above.
2. For the big decisions (modularization shape, DB strategy, shell UX, SMS
   parsing, LLM infra), present 2–3 options with a clear recommendation each —
   then ask me the questions above.
3. Then write the full plan documents. Planning only — no feature implementation
   in this session.
