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


## 2026-09 audit note

PR #99 is the current repo-wide hardening reference. Root `AGENTS.md` contains the
standing rules it introduced: executable module-boundary checks, PR release-candidate
promotion, lifecycle-aware Compose collection, the intentionally non-strict
intra-feature package layering, and the two owner-deferred AI audit policies.

When a planning doc still describes `requiredPermissions`, a hand-wired Apps grid,
Nutrition destructive migration, local JSON repair as open, or unconditional
post-merge rebuilding, treat it as stale and update that doc rather than reviving the
old architecture.
