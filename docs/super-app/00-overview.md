# Petu Super-App — Architecture Overview

Petu evolves from a single-purpose nutrition tracker into a modular **super app**: one
Android application hosting independent mini-apps (Nutrition, Spends, Period Tracker) behind a shared shell, with an extension contract that makes adding a
new mini-app a one-module job.

This is the current architecture reference. Start at [root AGENTS.md](../../AGENTS.md)
for task-specific reading; read this document for module/contract changes.

## Document index

| Doc | Contents |
|---|---|
| `00-overview.md` | Vision, locked decisions, module map, dependency rules |
| `01-mini-app-contract.md` | The `MiniApp` contract, registration, shell composition |
| `02-data-and-backup.md` | Per-app databases, DataStore strategy, backup v2 |
| `03-shared-infra.md` | The AI module (`:core:ai`), integrations, design system, MVI, result type, cross-cutting infra |
| `04-feature-specs/` | Per-mini-app functional specs (finance is the deepest) |
| [Notion project](https://app.notion.com/p/3f3c522b1f6881aeb585d5f404fbe6c9) | Plans, delivery status and next work |
| `adr/` | One ADR per major decision |

## Locked owner decisions

| # | Decision | Choice |
|---|---|---|
| 1 | Platform | **Native Kotlin/Compose.** Retired migration studies are historical references in Git. |
| 2 | Databases | **One Room database per mini-app** (`petu_database` stays as nutrition's DB to preserve existing data). |
| 3 | Finance + AI | **Honor the selected mini-app model.** Finance categorization/title extraction run exactly once against Spends' saved model (or the shared model when shared mode is enabled); there is no finance-only privacy gate or cross-provider fallback (ADR-003). |
| 4 | Distribution | **Play Store, one build.** Transaction ingestion runs entirely on `NotificationListenerService` (Play-compliant); the sideload-only `READ_SMS`/`SmsInboxSource` flavor was tried (ADR-005) and removed (ADR-009) - two APKs plus Google Play Protect blocking the sideloaded one on-device cost more than the historical-backfill capability delivered. |
| 5 | Shell UX | **Registry-driven dashboard.** Home renders registered mini-apps. Nutrition, Spends and Period are the complete shipped set; the former hidden apps were removed by owner decision. |
| 6 | App identity | **Current identity.** Namespace is `com.mrperfectlyfine.petu` and applicationId is `com.mrperfectlyfine.petu`; changing identity requires explicit owner choice and an upgrade/data plan. |
| 7 | Google Health | **Shared integration module** (`:core:integrations:googlehealth`), abstracted like the AI module so a future fitness mini-app can reuse it. |

An additional requirement cuts across everything: **all AI usage goes through one
pluggable module** (`:core:ai`) that supports any online provider (OpenAI, Anthropic,
Gemini, any OpenAI-compatible endpoint) *and* an on-device small LLM, with per-task
routing.

## Module map

```mermaid
graph TD
    APP[":app (shell)"] --> FN[":feature:nutrition"]
    APP --> FF[":feature:finance"]
    APP --> FP[":feature:period"]
    APP --> SH[":core:sharing"]
    FF --> SH
    FP --> SH
    SH --> SEC

    FN --> MA[":core:miniapp"]
    FF --> MA
    FP --> MA

    FN --> AI[":core:ai"]
    FF --> AI
    FP --> AI
    FN --> FIT[":core:integrations:googlehealth"]

    MA --> DS[":core:designsystem"]
    FN --> DS
    FF --> DS
    FP --> DS

    FN --> UI[":core:ui"]
    FF --> UI
    FP --> UI

    AI --> NET[":core:network"]
    FIT --> NET
    AI --> SEC[":core:security"]
    FIT --> SEC

    FN --> DB[":core:database"]
    FF --> DB
    FP --> DB

    FN --> BK[":core:backup"]
    FF --> BK
    FP --> BK

    DS --> CM[":core:common"]
    UI --> CM
    AI --> CM
    NET --> CM
    DB --> CM
    BK --> CM
    MA --> CM
```

### Module responsibilities

| Module | Owns |
|---|---|
| `:app` | Shell only: `App`, `MainActivity`, root `NavHost`, dashboard home screen, settings hub, DI aggregation. No feature logic. |
| `build-logic/` | Gradle convention plugins (`petu.android.library`, `petu.android.feature`, `petu.compose`, `petu.hilt`, `petu.room`) so new modules copy zero build config. |
| `:core:common` | `AppResult`/`AppError`, coroutine dispatcher qualifiers, date/time + currency formatting utilities. Pure Kotlin where possible. |
| `:core:designsystem` | `PetuTheme` (from `ui/theme/`), shared composables (cards, empty states, confirmation dialogs, list items, date pickers). No ViewModels. |
| `:core:ui` | The blessed MVI pattern: `PetuViewModel<State, Effect>`, effect collection helpers, common UI-state shapes. |
| `:core:network` | Ktor `HttpClient` factory + shared JSON config (replaces the three ad-hoc clients in `NetworkModule`). |
| `:core:database` | Room infra: shared converters, database-builder helper, common DAO test utilities. **No entities** — schemas belong to features. |
| `:core:datastore` | DataStore factory + typed preference helpers; owns the legacy `"settings"` file wrapper (see `02-data-and-backup.md`). |
| `:core:security` | `KeyVault` on `EncryptedSharedPreferences` (generalizes the existing Fitbit-only `SecurityModule`) for API keys and OAuth tokens. |
| `:core:ai` | The LLM abstraction: provider SPI (OpenAI/Anthropic/Gemini/OpenAI-compatible/local), local inference engine + model manager, task router, model catalog, prompt/schema execution. See `03-shared-infra.md`. |
| `:core:integrations:googlehealth` | Native Google authorization, encrypted account binding via `:core:security`, account-bound nutrition API client. First instance of the shared-integration pattern. |
| `:core:miniapp` | The `MiniApp` contract interfaces + `MiniAppRegistry`. Interfaces only; zero feature knowledge. |
| `:core:backup` | Backup engine: versioned zip envelope, `BackupContributor` contract, legacy v1 import, SAF plumbing, auto-backup scheduling. |
| `:core:sharing` | Common People entity/DAO/repository/UI, pinned-device nearby transport and shell lifecycle. Feature adapters own their payloads, consent, outboxes and replay receipts. |
| `:feature:nutrition` | Everything the app does today, moved (see `04-feature-specs/nutrition.md`). |
| `:feature:finance` / `:feature:period` | Spends and Period, with independent data, routes, workers and backups (see their specs). |

## Dependency rules (enforced, not aspirational)

1. **Feature modules never depend on other feature modules.** Cross-app needs go
   through a `:core:*` contract or don't happen.
2. `:feature:*` may depend on any `:core:*`; `:core:*` never depends on `:feature:*`.
3. `:app` depends on all features and cores — it is the only aggregation point.
4. `:core:miniapp` stays contract-only: it may depend on `:core:common`,
   `:core:designsystem`, and navigation/compose artifacts, nothing else.
5. `:core:ai` knows nothing about nutrition, finance, or any feature. Features hand it
   prompts, schemas, and routing policies; it hands back typed results.

The root `verifyModuleBoundaries` task makes rules 1–2 executable in CI: feature →
feature and core → feature project dependencies fail the build. Convention plugins
still provide common Android/Compose/Hilt configuration, but architecture does not
depend on reviewers noticing a suspicious Gradle line.

## "Add mini-app #5" checklist (the invariant this refactor must achieve)

1. Create `:feature:newapp` from the module template (one `build.gradle.kts` line:
   `id("petu.android.feature")`).
2. Implement `NewAppMiniApp : MiniApp` and bind it with `@Binds @IntoSet` in one Hilt
   module inside the feature.
3. Add `include(":feature:newapp")` to `settings.gradle.kts`.
4. Add `implementation(project(":feature:newapp"))` to `app/build.gradle.kts`.

Nothing else: no shell edits, no navigation edits, no settings-screen edits, no backup
edits. Nav graph, settings entries, backup participation, and background workers all
flow from the contract (`01-mini-app-contract.md`) - confirmed generic by reading
`AppNavHost.kt`/`BackupContributorRegistry.kt`/`MiniAppInitializer.kt` directly.

The registry replaces hard-wired shell composition. `AppNavHost` and
`DashboardScreen` now iterate `MiniAppRegistry`; shell visibility lives in
`MiniAppManifest.visibleInShell`, and feature foreground work uses
`MiniApp.onAppForegroundChanged`. Adding a visible mini-app no longer requires a
named Home callback/card parameter or shell import.
## Retired mini-apps

The owner removed Todo, Notes and Net Worth completely from shipped code, Gradle
registration, navigation, DI, workers/listeners, schemas, backup contributors and
feature specs. The former preservation-by-hiding policy is superseded. Historical
progress records describe past work, not modules to restore. Old work/alarm/channel
identifiers exist only for upgrade cleanup and backup regression fixtures.
Upgrade cleanup deletes the three retired Room stores/sidecars and Investments
consent files, leaving retained stores and user-selected archives intact. Imports
skip their unregistered domains; new exports contain only shell and retained apps.
Finance's persisted transaction categories remain independent of the removed app.
