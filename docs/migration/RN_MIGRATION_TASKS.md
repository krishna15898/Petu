# React Native Migration Master Plan & Task Backlog

## Purpose
This document is the durable implementation backlog for migrating Petu from the current Android-native app to a React Native app that can run on Android and iOS. It is intended to be read across sessions and updated iteratively.

## How to use this file
- Treat each section as an epic.
- Convert checklist items into issues/PRs in small batches.
- Keep statuses updated at least once per session.
- Add decisions to ADRs under `docs/migration/adrs/` when architecture choices are finalized.

## Status legend
- [ ] Not started
- [~] In progress
- [x] Completed
- [!] Blocked

---

## Epic 0 — Migration governance and baseline docs
**Goal:** Establish delivery structure and non-ambiguous scope before code migration.

### Tasks
- [x] Create `docs/migration/01-current-architecture.md` with module map of current Android app.
- [x] Create `docs/migration/02-target-rn-architecture.md` with target layers (app, feature, domain, data, platform adapters).
- [x] Create `docs/migration/03-phase-plan.md` with sprint-by-sprint deliverables.
- [x] Create `docs/migration/04-testing-strategy.md` with test pyramid and required quality gates.
- [x] Create `docs/migration/05-risk-register.md` and track mitigations for each risk below.
- [x] Define ownership by vertical slice (analysis, capture, settings, auth, storage).
- [x] Define Definition of Done (DoD) for migration PRs (tests/docs/telemetry/rollback notes).
- [x] Decide and document release strategy (parallel native maintenance vs RN cutover).

### Deliverables
- Migration docs folder complete and versioned.
- Governance cadence and ownership clear.

---

## Epic 1 — Platform-agnostic domain contracts
**Goal:** Uncouple business logic from Android APIs and express core contracts for RN.

### Tasks
- [x] Write `docs/migration/contracts/domain-contracts.md` describing core interfaces:
  - analysis
  - meal log
  - saved meals
  - nutrition targets
  - preferences
  - backup
  - fitbit auth/logging
- [x] Build a migration matrix file mapping current classes to RN targets (`docs/migration/matrices/class-mapping.md`).
- [x] Mark each Android class as:
  - portable
  - adapter-needed
  - android-only
- [x] Define canonical domain model schemas for RN (meal, nutrient, target, backup payload, user prefs).
- [x] Replace route-passed JSON payload strategy with ID/store-based strategy in target architecture docs.

### Deliverables
- Shared domain contract docs and clear mapping from existing Kotlin code.

---

## Epic 2 — AI model/provider contract hardening
**Goal:** Stabilize provider behavior and model selection so RN migration inherits reliable behavior.

### Tasks
- [x] Create a single source of truth for model IDs and metadata (`docs/migration/contracts/model-catalog.md`).
- [x] Resolve model ID inconsistencies (default selected model must exist in catalog, including legacy-ID migration mapping).
- [x] Define provider capability matrix (`supportsImage`, `supportsText`, `supportsEditPrompt`, `supportsOffline`).
- [x] Remove/avoid silent fallbacks for unknown models; define explicit error handling UX.
- [x] Define response schema validation rules for parsed nutrition data.
- [x] Add fixture-based contract tests plan for Gemini and OpenAI responses.
- [x] Document local/offline model roadmap and non-goals for v1 RN parity.

### Deliverables
- Stable provider contract and migration-ready model catalog.

---

## Epic 3 — Cross-platform data, storage, and backup architecture
**Goal:** Design RN-compatible data persistence with migration path from existing backups.

### Tasks
- [~] Choose RN local database technology and record ADR (draft proposed; pending sign-off).
- [x] Define schema mapping from Room entities to RN entities.
- [x] Define image storage strategy for RN and naming/path conventions.
- [x] Define secure storage strategy for tokens/secrets on Android+iOS.
- [x] Specify backup format versioning policy and compatibility guarantees.
- [x] Implement backup import compatibility plan for existing Android-exported JSON.
- [x] Define replace-all import behavior, conflict handling, and corruption handling.
- [x] Specify data migration scripts/utilities if needed.

### Deliverables
- Approved persistence architecture and backup compatibility plan.

---

## Epic 4 — Fitbit auth/session and API logging parity
**Goal:** Rebuild Fitbit integration as a platform-neutral service with robust token lifecycle.

### Tasks
- [~] Define RN OAuth redirect/deep-link flow for Android+iOS (draft proposed; pending sign-off).
- [~] Define shared Fitbit auth contract (draft proposed; pending sign-off):
  - exchange code
  - refresh token
  - token expiry handling
  - logout/clear token
- [x] Define standardized nutrient-to-Fitbit parameter mapper.
- [x] Define retry/backoff behavior for API failures.
- [x] Define error taxonomy and user-facing messages (network/auth/server/validation).
- [x] Add contract test plan with token refresh and retry scenarios.

### Deliverables
- Fitbit parity architecture and testable contract.

---

## Epic 5 — Navigation and state migration strategy
**Goal:** Move from ViewModel + route-arg-heavy flow to RN navigation/state patterns.

### Tasks
- [x] Create screen parity matrix from current routes to RN navigation graph.
- [~] Define state management approach (store/query/local component state) and ADR (draft proposed; pending sign-off).
- [x] Define where each current ViewModel responsibility maps in RN.
- [x] Define navigation payload standards (prefer IDs over serialized JSON in routes).
- [x] Define side-effect orchestration strategy (analysis calls, save/update/delete, backup triggers).
- [x] Define deep-link handling for app routes and OAuth callbacks.

### Deliverables
- RN navigation/state plan with parity checklist.

---

## Epic 6 — Testing strategy and CI quality gates
**Goal:** Ensure migration is safe and incremental with measurable confidence.

### Tasks
- [x] Define test pyramid with required suites:
  - domain unit tests
  - service adapter contract tests
  - component tests
  - E2E journeys
- [x] Define minimum coverage targets by layer.
- [x] Create deterministic API fixtures for AI and Fitbit adapters.
- [x] Define CI gates (lint, format, typecheck, unit tests, contract tests, E2E smoke).
- [x] Define backup round-trip tests using versioned fixtures.
- [x] Define release-blocking checks for each phase.

### Deliverables
- Documented and enforceable quality gates for iterative migration.

---

## Epic 7 — Pre-migration cleanup in current codebase
**Goal:** Remove known structural inconsistencies that can confuse migration.

### Tasks
- [ ] Audit package naming/application IDs and align conventions.
- [ ] Fix/flag files with inconsistent packaging or architecture drift.
- [ ] Mark placeholder modules explicitly as `TODO-migration` with owners and due phases.
- [ ] Identify dead/commented modules and decide keep/remove.
- [x] Add `docs/migration/MIGRATION_NOTES.md` to track cleanup decisions and rationale.

### Deliverables
- Cleaner baseline to reduce migration ambiguity.

---

## Epic 8 — Iterative execution roadmap
**Goal:** Sequence delivery in small, reversible increments.

### Proposed phases

#### Phase 0 (Setup)
- [x] Complete Epics 0 and 1 docs.
- [~] Finalize ADRs for DB + state + auth flow (drafted; awaiting sign-off).
- [x] Define first implementation sprint scope.

#### Phase 1 (Foundations)
- [ ] Establish RN workspace scaffolding and package boundaries.
- [ ] Implement foundational data and service adapters (no full feature parity yet).
- [ ] Stand up CI pipelines for RN checks.

#### Phase 2 (Core meal flow)
- [ ] Implement capture/input → analyze → save → daily log core path in RN.
- [ ] Validate parity against current app behavior.

#### Phase 3 (Settings and backup)
- [ ] Implement model settings, targets, export/import, and theming in RN.
- [ ] Verify backup compatibility and restore behavior.

#### Phase 4 (Fitbit + hardening)
- [ ] Implement Fitbit full parity including refresh/retry edge cases.
- [ ] Run full E2E and rollout readiness checklist.

---

## Session task board (update each session)

### Next up (recommended order)
1. [ ] PR A: Scaffold RN workspace and enforce baseline CI jobs (lint/typecheck/unit).
2. [ ] PR B: Implement backup V1 parser/validator/normalizer + fixture tests.
3. [ ] PR C: Implement DB repositories and image/secure-storage adapters.
4. [ ] PR D: Implement Fitbit auth callback + token refresh/retry foundations.
5. [ ] PR E: Implement typed RN navigation params + analysis draft flow skeleton.
6. [~] Finalize ADR sign-off for state/database/OAuth decisions.

### In progress
- [~] Starting Phase 1 execution using `09-next-implementation-steps.md` PR slicing plan.
- [~] Breaking import utilities into implementation tickets (parser/validator/normalizer/transaction/reporting).
- [~] Preparing implementation sequence for Fitbit/auth hooks and deep-link parser utilities.

### Done
- [x] Identified migration risks and transformed them into actionable epics/tasks.
- [x] Added foundational migration docs (architecture, phase plan, tests, risk register, contracts, mapping, notes).
- [x] Added ADR drafts for state management, local database, and OAuth/deep-link strategy.
- [~] ADRs for state, DB, and OAuth/deep-link strategy drafted; acceptance pending sign-off.
- [x] Added governance, ownership, DoD, and release strategy documentation.
- [x] Added model catalog, provider capability matrix, response validation rules, and canonical domain schemas.
- [x] Added storage schema mapping (Room -> RN) and navigation screen parity matrix for implementation handoff.
- [x] Added data lifecycle/storage policy covering image naming, secure token storage, backup versioning, and replace-all corruption handling rules.
- [x] Added Android V1 backup import compatibility plan and migration utility specification with fixture-based validation coverage.
- [x] Added Fitbit integration contract (OAuth/session lifecycle, mapper rules, retry/error taxonomy, and contract test scenarios).
- [x] Added ViewModel-to-RN responsibility mapping and side-effect ownership boundaries.
- [x] Added deep-link route table and validation/error-handling contract for app and OAuth callbacks.
- [x] Added CI quality gates, coverage targets, fixture catalog, backup round-trip checks, and phase release blockers.
- [x] Added execution-ready next-step implementation plan with PR slicing (`09-next-implementation-steps.md`).

### Blockers
- [~] Decide RN stack preferences (Expo vs bare RN, state library, DB library) pending sign-off.

---

## PR checklist for migration work
- [ ] Scope is small and phase-aligned.
- [ ] Docs updated in `docs/migration/`.
- [ ] ADR added/updated when architecture decisions changed.
- [ ] Tests added/updated according to phase requirements.
- [ ] Risks and follow-ups documented.
