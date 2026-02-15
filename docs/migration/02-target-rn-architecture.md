# Target React Native Architecture

## Goals
1. Shared business rules independent of mobile platform APIs.
2. Feature-by-feature migration with parity checkpoints.
3. Stable adapter boundaries for AI providers, storage, and Fitbit.

## Proposed layers
- `app/`: entrypoint, providers, navigation container, app-level wiring
- `features/`: UI screens/hooks/use-cases grouped by feature
- `domain/`: pure TS models + service interfaces + policy logic
- `data/`: repositories/adapters implementing domain interfaces
- `platform/`: camera/filesystem/secure storage/deep-link adapters

## Feature boundaries
- `features/capture`
- `features/analysis`
- `features/log`
- `features/savedMeals`
- `features/settings`
- `features/targets`
- `features/fitbit`

## Data flow pattern
1. UI interaction triggers feature hook/use-case.
2. Use-case calls domain interface(s).
3. Data adapters call remote/local providers.
4. Result mapped to UI state + persisted as needed.

## Navigation strategy
- Use route params only for lightweight IDs and mode flags.
- Avoid large serialized JSON payloads in navigation.
- Keep transient editing state in feature store/screen state.

## State management strategy (draft)
- Server/network state: React Query
- App/feature local state: Zustand (or Redux Toolkit if team preference)
- Form-heavy screens: component state + schema validation

## Adapter seams to keep strict
- Analyzer providers (Gemini/OpenAI/local)
- Meal repository and target repository
- Backup import/export engine
- Fitbit auth + food log service
- Secure token storage

## Migration rule
No feature enters RN UI without:
- domain interface defined,
- adapter contract tested,
- parity criteria documented.


## Proposed implementation defaults (pending sign-off)
- RN runtime: bare React Native workflow.
- Server-state: React Query.
- Client cross-screen state: Zustand.
- Local DB: SQLite with typed repositories.
- Navigation payloads: IDs + mode flags only (no serialized JSON blobs).
