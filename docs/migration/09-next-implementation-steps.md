# Next Implementation Steps (Execution Plan)

## Goal
Move from planning docs to executable RN migration work with minimal risk and measurable checkpoints.

## Step 1 — Platform + workspace bootstrap (Week 1)
1. Scaffold RN workspace with agreed package boundaries:
   - `app/`
   - `features/`
   - `domain/`
   - `data/`
   - `platform/`
2. Add baseline tooling:
   - TypeScript strict mode
   - ESLint + Prettier
   - test runner setup (unit + contract)
3. Create CI skeleton jobs:
   - lint
   - typecheck
   - unit

### Deliverables
- RN app builds locally (Android + iOS simulators).
- CI baseline passes on empty scaffold.

## Step 2 — Backup import pipeline implementation (Week 1–2)
Implement utilities defined in `backup-import-compatibility-plan.md`:
1. `parseBackupBundle`
2. `validateBackupV1`
3. `migrateLegacyModelId`
4. `normalizeV1ToRuntime`
5. `applyReplaceAllTransaction`
6. `buildImportReport`

### Deliverables
- Fixture tests for V1 minimal/complete/corrupt cases passing.
- Transaction rollback behavior verified.

## Step 3 — Core repositories + storage adapters (Week 2)
1. Implement RN DB schema based on storage mapping matrix.
2. Implement image storage adapter with orphan cleanup hooks.
3. Implement secure auth store adapter for Fitbit tokens.

### Deliverables
- Repository contract tests pass.
- Image + secure storage adapter tests pass.

## Step 4 — Fitbit auth and deep-link handler foundations (Week 2–3)
1. Implement `fitbitCallbackHandler` with PKCE state validation.
2. Implement auth session lifecycle store (`connected/refreshing/expired`).
3. Implement retry/backoff wrapper and typed Fitbit errors.

### Deliverables
- Fitbit contract tests pass for auth success/expired/retry scenarios.

## Step 5 — Navigation + analysis foundations (Week 3)
1. Implement typed route params with IDs only.
2. Implement analysis draft store and hook boundaries.
3. Integrate meal save/update/delete mutation flow with query invalidation.

### Deliverables
- No JSON payloads in routes.
- Core flow skeleton (capture/text -> analysis draft -> save) operational.

## PR slicing strategy (required)
- PR A: RN scaffold + CI baseline
- PR B: backup parser/validator/normalizer + fixtures
- PR C: DB + image + secure storage adapters
- PR D: Fitbit auth + deeplink foundation
- PR E: navigation typed params + analysis flow skeleton

## Definition of done for this execution batch
- CI quality gates from `08-ci-quality-gates-and-fixtures.md` active for at least lint/typecheck/unit/contract.
- Migration notes updated after each PR with actual module paths.
- Taskboard status updated after each PR (not end-of-sprint only).
