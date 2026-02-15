# Phase 1 - First Implementation Sprint Scope

## Sprint objective
Stand up RN foundation skeleton with agreed architecture defaults and establish CI/test baseline without attempting full feature parity.

## In scope
1. Create RN project workspace (bare RN) with Android + iOS build sanity.
2. Set up base folders aligned to target architecture:
   - `app/`
   - `features/`
   - `domain/`
   - `data/`
   - `platform/`
3. Implement initial domain contracts in TypeScript from `domain-schemas.md`.
4. Implement repository interface stubs for meals/preferences/analyzers.
5. Wire state scaffolding:
   - React Query provider
   - Zustand store shell for app state
6. Add baseline CI jobs:
   - lint
   - typecheck
   - unit test command
7. Add seed test fixtures for analyzer and backup contract tests.

## Out of scope
- Camera parity implementation
- Fitbit end-to-end implementation
- Full data migration/import behavior
- Complete UI parity

## Acceptance criteria
- App boots in RN on both platforms in dev mode.
- Directory architecture and providers are in place.
- CI checks run green for lint/typecheck/tests.
- Initial fixture set committed and referenced in test strategy.
