# ADR-002: One Room Database per Mini-App

**Status:** Accepted (2026-07-05, confirmed by owner)

## Context

Today one `AppDatabase` (v5, destructive-migration fallback, `petu_database`) holds
all entities. With four+ mini-apps, a single DB means one global schema version,
lockstep migrations, and a shell-adjacent module that must know every entity —
directly against the isolation goal.

## Decision

Each mini-app owns its own Room database: nutrition keeps the existing
`petu_database` file (preserving installed users' data); finance/todo/notes create
`finance.db` / `todo.db` / `notes.db`. `:core:database` provides builder/converter
infra only — no schemas.

Finance data relies on Android file-based encryption (minSdk 29 ⇒ always on) plus
the local-only-by-default AI policy; **no SQLCipher in v1** — the marginal threat
model (unlocked rooted-device extraction) doesn't justify the native-lib size,
cursor overhead, and backup complexity for data that never leaves the device.
Revisit if sync ever arrives.

## Alternatives considered

- **Single shared DB, per-feature tables:** fewer files, but couples all features
  into one migration pipeline and one schema owner; no cross-app joins exist to
  justify it; rejected.
- **SQLCipher for finance.db:** see above; deferred.

## Consequences

- Independent versioning: a finance schema change never touches nutrition.
- Backup contributors map 1:1 to databases.
- No cross-app SQL ever; any future cross-app query must go through repositories
  behind a `:core:*` contract (deliberate friction).
- Multiple Room instances cost a little memory; negligible at this scale.
