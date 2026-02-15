# CI Quality Gates, Coverage Targets, and Fixture Strategy

## Purpose
Operationalize Epic 6 with concrete CI gates, coverage targets, fixtures, and phase release blockers.

## 1) Test pyramid requirements
| Layer | Scope | Minimum suite |
|---|---|---|
| Unit tests | pure domain logic (mapping/parsing/normalization) | required |
| Contract tests | analyzer adapters + Fitbit adapters + backup import pipeline | required |
| Component tests | RN screens/hooks with mocked services | required |
| E2E smoke | core user journeys across app runtime | required per phase gate |

## 2) Coverage targets
| Layer | Target |
|---|---|
| Domain utilities | >= 85% line coverage |
| Service/adapters | >= 80% line coverage |
| Feature hooks/components | >= 70% line coverage |
| Critical flows (backup import, fitbit sync, analyze/save) | branch coverage >= 75% |

## 3) Deterministic fixture catalog
### AI fixtures
- `fixtures/ai/gemini-analyze-success.json`
- `fixtures/ai/openai-analyze-success.json`
- `fixtures/ai/invalid-nutrient-shape.json`
- `fixtures/ai/edit-prompt-success.json`

### Fitbit fixtures
- `fixtures/fitbit/auth-token-success.json`
- `fixtures/fitbit/auth-refresh-expired.json`
- `fixtures/fitbit/food-log-success.json`
- `fixtures/fitbit/food-log-429.json`

### Backup fixtures
- `fixtures/backup/v1-minimal.json`
- `fixtures/backup/v1-complete.json`
- `fixtures/backup/v1-legacy-model-id.json`
- `fixtures/backup/v1-corrupt-nutrients.json`

## 4) CI gate pipeline (required jobs)
1. `lint` (TS/ESLint + formatting check)
2. `typecheck` (tsc noEmit)
3. `unit` (domain + utility tests)
4. `contract` (analyzer/fitbit/backup contracts with fixtures)
5. `component` (RN UI/hook tests)
6. `e2e-smoke` (phase-dependent)
7. `schema-compat` (backup/schema compatibility validation)

## 5) Backup round-trip and compatibility checks
- V1 import -> runtime normalize -> V1 export round-trip retains required fields.
- Legacy model IDs are migrated prior to catalog validation.
- Corrupt V1 fixtures fail transactionally (no partial writes).

## 6) Release-blocking checks by phase
| Phase | Blocking checks |
|---|---|
| Phase 1 | lint + typecheck + unit + contract baseline pass |
| Phase 2 | above + e2e-smoke for analyze/save/log flow |
| Phase 3 | above + backup round-trip + import compatibility suite |
| Phase 4 | above + Fitbit auth/refresh/log contract + e2e edge cases |

## 7) Reporting and governance
- CI must publish per-layer coverage summary on each PR.
- Failed release blockers require explicit waiver note in migration notes.
- PR DoD requires linking to relevant CI job results.
