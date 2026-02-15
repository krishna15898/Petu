# React Native Migration Phase Plan

## Phase 0 — Architecture & governance (current)
### Outcomes
- Migration docs baseline complete.
- ADRs recorded for key stack decisions.
- Initial risk register and class mapping established.

### Exit criteria
- Current/target architecture docs approved.
- Phase 1 scope agreed.

## Phase 1 — Foundations
### Scope
- RN workspace scaffold.
- Domain interfaces and initial adapters for preferences, meals, and analyzers.
- CI baseline (lint/typecheck/unit).

### Exit criteria
- Build runs on Android and iOS simulators.
- Core adapters have contract tests.

## Phase 2 — Core meal flow
### Scope
- Capture/text input -> analyze -> save/update/delete -> daily log list.
- Data persistence and image handling path working.

### Exit criteria
- Primary meal journey parity achieved.
- E2E smoke for core flow passing.

## Phase 3 — Settings and data lifecycle
### Scope
- Model selection, targets, themes, backup/export/import.
- Migration compatibility for existing backup JSON.

### Exit criteria
- Backup round-trip and import compatibility tests passing.

## Phase 4 — Fitbit and hardening
### Scope
- Fitbit OAuth, token refresh, log/update/delete parity.
- Reliability hardening, observability, rollout controls.

### Exit criteria
- Fitbit happy/edge flows tested.
- Release readiness checklist complete.
