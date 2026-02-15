# ADR-0002: React Native Local Database

## Status
Accepted

## Context
Current app relies on Room for meals, targets, and saved meals. RN migration needs local relational querying, good performance, and maintainable schema migrations on Android and iOS.

## Decision (proposed)
Use **SQLite + typed repository layer** as the RN local database strategy for parity phases.

## Consequences
### Positive
- Familiar relational model aligns with current Room schema.
- Easier backup/import mapping to JSON snapshots.

### Negative
- Need custom query/migration discipline.
- May require additional abstractions for reactive query ergonomics.

## Alternatives considered
- WatermelonDB
- Realm
- MMKV/AsyncStorage (rejected for structured query needs)

## Open questions
- Which migration toolchain and schema versioning convention will we enforce?
