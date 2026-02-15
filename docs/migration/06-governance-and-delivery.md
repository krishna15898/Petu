# Governance, Ownership, and Delivery Model

## Vertical ownership
| Vertical | Scope | Primary owner role | Backup owner role |
|---|---|---|---|
| Analysis | AI prompting, parsing, edit-with-AI, model wiring | Mobile FE Engineer | Platform Engineer |
| Capture | Camera/gallery/text input flows and image handling | Mobile FE Engineer | QA Engineer |
| Log & Targets | Meal log, daily totals, target calculation | Mobile FE Engineer | Data Engineer |
| Settings & Backup | Theme/model settings, export/import, auto backup | Platform Engineer | Mobile FE Engineer |
| Fitbit/Auth | OAuth callback handling, token lifecycle, Fitbit log parity | Platform Engineer | Security Engineer |
| Data Platform | Local DB schema, migrations, repository abstractions | Data Engineer | Platform Engineer |
| Quality | CI, test fixtures, E2E gates, release checks | QA Engineer | Platform Engineer |

## Definition of Done (DoD) for migration PRs
A migration PR is done only when all are true:
1. Scope is aligned to a single phase objective.
2. Docs are updated (`RN_MIGRATION_TASKS.md`, relevant migration docs, ADR if decision changed).
3. Tests added/updated for touched behavior according to phase quality gates.
4. Risks and follow-up actions are recorded in risk register/notes.
5. Rollback or fallback behavior is documented for user-facing flows.
6. Data compatibility impact (if any) is explained.

## Delivery cadence
- Iteration length: 2 weeks.
- Mid-iteration architecture checkpoint (30 min).
- End-of-iteration migration review:
  - demo
  - test report
  - risk updates
  - next sprint cut.

## Release strategy (chosen)
**Parallel-track migration:** Keep native Android app maintained while RN app reaches parity.

### Milestones
1. Internal alpha (core meal flow parity)
2. Team beta (settings/backup parity)
3. Fitbit parity beta
4. Controlled production rollout

### Rollout guardrails
- Feature flags for incomplete RN modules.
- Crash-free threshold before widening rollout.
- Backup/import compatibility verification before production rollout.
