# Super-App Progress Tracker

Living document — update this whenever a phase or PR lands. See `05-roadmap.md` for
what each phase means and `00-overview.md` for the overall architecture.

**Current phase:** P4 (shell + contract + carve out `:feature:nutrition`), in progress.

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

**Dropped/reverted along the way:**
- Compose Preview screenshot-in-CI (part of #11's follow-up) — the `com.android.compose.screenshot` plugin (alpha) never produced output against pinned AGP; reverted, kept the preview-APK infra.
- React Native migration path (PRs #1–4, `docs/migration/`) — explored and shelved; this project is native Kotlin/Compose (locked decision #1 in `00-overview.md`).

## In progress

- **P4.5 — Physical module move**: relocate nutrition's domain/data/ui code from `:app` into `:feature:nutrition`; `:app` becomes shell-only (per the "add mini-app #5" checklist in `00-overview.md`).

## Needs on-device verification

- **P4.4's PKCE switch (#20, merged)** — Fitbit OAuth moved from client-secret auth to Authorization Code + PKCE. CI can't exercise a live OAuth flow, so this needs a real Fitbit-connect test on device: confirm connect, log/edit/delete a meal, and app-restart token refresh all still work. May require re-registering the Fitbit developer-console app as a "Public" client.

## Remaining

- **P5 — Backup v2**: `:core:backup` engine, zip envelope, `BackupContributor` contract, nutrition contributor (meals + saved meals + images + profile), legacy v1 import.
- **P6 — `:feature:todo`**
- **P7 — `:feature:notes`**
- **P8 — Local LLM engine**: MediaPipe on-device inference, `ModelManager`, Settings > AI local-model UI.
- **P9 — `:feature:finance`**: ledger (9a), ingestion/categorization (9b), investments (9c).
- **P10 — Hardening**: identity rename (`com.petu.*`), Room migrations (drop `fallbackToDestructiveMigration`), release build config (minify, signing), CI coverage across all modules. **This is where standard production rigor (strict lint, full test coverage, security review) actually gets applied — deliberately deferred until here; see `AGENTS.md`.**

## Release checklist (rough — refine when P10 starts)

- [ ] All P0–P9 phases landed and smoke-tested on-device
- [ ] Backup v2 round-trip verified (export → wipe → import → equivalent state)
- [ ] Identity rename executed (data migration path proven first)
- [ ] Release build: minify + resource shrinking + real signing config (not the shared debug key)
- [ ] Store listing assets, privacy policy (needed given AI/Fitbit/finance data handling)
- [ ] Play Store review pass (target API level, permissions justification, data-safety form)
