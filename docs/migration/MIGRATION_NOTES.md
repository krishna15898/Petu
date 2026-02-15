# Migration Notes

## 2026-02-15
- Initialized migration documentation baseline.
- Added first-pass architecture docs, phase plan, testing strategy, risk register, domain contracts, and class mapping matrix.
- Next expected outputs:
  1. ADRs for state management, database, and OAuth deep-link strategy.
  2. Model catalog + provider capability matrix.
  3. Expanded class mapping coverage.

- Added ADR drafts:
  - `ADR-0001-state-management.md`
  - `ADR-0002-local-database.md`
  - `ADR-0003-oauth-deeplink-strategy.md`

- Added governance and delivery model doc (`06-governance-and-delivery.md`) with vertical ownership, DoD, and parallel-track release strategy.
- Added canonical domain schemas (`contracts/domain-schemas.md`).
- Added model catalog and provider capability matrix (`contracts/model-catalog.md`) including default model policy and validation/error handling rules.
- Drafted ADR-0001/0002/0003 and proposed stack defaults (bare RN + React Query + Zustand + SQLite), pending sign-off.
- Added `07-phase1-sprint-scope.md` and marked Phase 0 sprint-scope planning complete.

- Applied review resolution pass to align ADR/task statuses with pending sign-off state and added `REVIEW_RESOLUTIONS.md`.

- Addressed review comments: added V1-compatible `MealLogV1` numeric ID/timestamp schema and legacy model-ID migration map before fail-fast validation.
- Added `docs/AGENTS_INDEX.md` to keep a durable index of agent rule sources and pre-change workflow checklist.

## 2026-02-15 (Session: Phase 1 planning continuation)
- Added `docs/migration/matrices/storage-schema-mapping.md` to lock Room->RN schema semantics, including V1 backup compatibility and UUID/legacy ID dual-tracking.
- Added `docs/migration/matrices/screen-parity-matrix.md` to define Android route parity and enforce ID-based RN navigation payloads.
- Updated `RN_MIGRATION_TASKS.md` statuses for completed matrix work (class classification, schema mapping, and screen parity).
- Next focus: convert mapping docs into implementation-ready adapter interface stubs (backup/image/token storage + route param typing).

## 2026-02-15 (Session: Epic 3 policy definition)
- Added `docs/migration/contracts/data-lifecycle-storage-policy.md` to define:
  - image storage scope, naming/path conventions, and cleanup behavior,
  - secure storage policy for Fitbit tokens/PKCE data,
  - backup versioning policy (V1 support + V2 rollout guardrails),
  - replace-all import conflict/corruption handling requirements.
- Updated `RN_MIGRATION_TASKS.md` to mark Epic 3 definition tasks completed for image storage, secure storage, backup versioning, and replace-all behavior policy.
- Next focus: implement backup import compatibility plan and fixture-based validation workflow.

## 2026-02-15 (Session: Backup import compatibility planning)
- Added `docs/migration/contracts/backup-import-compatibility-plan.md` with a transaction-safe V1 import pipeline, validation matrix, legacy model-ID migration step, fixture plan, and observability/UX contract.
- Specified migration utility module boundaries for parser/validator/normalizer/snapshot/transaction/reporting workflows.
- Updated `RN_MIGRATION_TASKS.md` to mark backup import compatibility plan and data migration utilities specification as complete.
- Next focus: start implementation tickets for import utilities and wire fixture tests into CI contract-test flow.

## 2026-02-15 (Session: Epic 4/5/6 contract expansion)
- Added `docs/migration/contracts/fitbit-integration-contract.md` with OAuth/deep-link callback contract, token lifecycle, nutrient mapper policy, retry/backoff behavior, typed error taxonomy, and fixture-backed contract-test scenarios.
- Added `docs/migration/matrices/viewmodel-responsibility-mapping.md` to map Android ViewModel responsibilities into RN hooks/services and state ownership boundaries.
- Added `docs/migration/contracts/navigation-side-effects-and-deeplinks.md` to finalize navigation payload constraints, side-effect owner boundaries, deep-link route table, and validation behavior.
- Added `docs/migration/08-ci-quality-gates-and-fixtures.md` to define coverage targets, deterministic fixtures, CI jobs, backup round-trip checks, and phase release blockers.
- Updated `RN_MIGRATION_TASKS.md` to mark Epic 4, Epic 5, and Epic 6 definition tasks completed where covered by the new contracts.
- Next focus: implement RN foundations (workspace scaffolding + import utilities + fitbit/deeplink hooks) and attach these specs to implementation PRs.

## 2026-02-15 (Session: Next-step execution plan)
- Added `docs/migration/09-next-implementation-steps.md` with a concrete PR slicing sequence (A-E) to move from planning to implementation.
- Updated `RN_MIGRATION_TASKS.md` "Next up" section from doc-creation history to actionable implementation PRs.
- Updated in-progress status to track Phase 1 execution against the new implementation plan.
- Next focus: deliver PR A (RN workspace scaffold + baseline CI jobs).
