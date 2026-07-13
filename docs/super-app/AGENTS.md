# This directory

The architecture plan and living spec for the super-app refactor. Read in this order:

1. `00-overview.md` — vision, locked decisions, module map, dependency rules
2. `01-mini-app-contract.md` — the `MiniApp` interface every feature implements
3. `02-data-and-backup.md` — per-app databases, DataStore strategy, backup v2
4. `03-shared-infra.md` — `:core:ai`, integrations, design system, MVI, `AppResult`
5. `04-feature-specs/` — per-mini-app functional specs
6. `05-roadmap.md` — the phase plan
7. `PROGRESS.md` — **check this first** for what's actually been built vs. still planned
8. `adr/` — one ADR per major decision, for the "why," not the "what"

See the root `AGENTS.md` for how to work in this repo day-to-day (CI as the build
oracle, module conventions, PR slicing). This directory is the "what to build,"
that one is the "how to build it here."

If you implement something that deviates from what these docs describe, update the
doc in the same PR — don't let them drift into stale aspirational documents.
