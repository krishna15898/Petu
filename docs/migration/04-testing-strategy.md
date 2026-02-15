# Migration Testing Strategy

## Objectives
- Preserve functional parity while migrating incrementally.
- Catch regressions early at adapter/domain boundaries.
- Keep each phase releasable.

## Test pyramid
1. **Unit tests (highest volume)**
   - Domain model mapping
   - Nutrient normalization and validation
   - Prompt construction and parser safety
2. **Contract tests**
   - Analyzer adapters (Gemini/OpenAI)
   - Fitbit API client behavior (auth/refresh/retry)
   - Backup import/export schema compatibility
3. **Component tests**
   - Screen states, interactions, and error rendering
4. **E2E smoke**
   - Core meal log journey
   - Backup restore journey
   - Fitbit connect + log path (mocked where needed)

## Minimum quality gates by phase
- Phase 1: lint + typecheck + unit + adapter contract tests in CI.
- Phase 2: add component tests for analysis/log screens + 1 E2E smoke.
- Phase 3: backup compatibility fixture suite mandatory.
- Phase 4: Fitbit token refresh/retry contract tests mandatory.

## Coverage guidance
- Domain and data adapters: target >=80% statement coverage.
- UI components: behavior-focused rather than absolute coverage target.

## Fixtures
Store deterministic fixtures under `docs/migration/fixtures/` (later moved to test package):
- `openai_response_success.json`
- `gemini_response_success.json`
- `fitbit_foodlog_success.json`
- `app_backup_v1.json`
