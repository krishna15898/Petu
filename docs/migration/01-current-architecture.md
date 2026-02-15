# Current Architecture (Android Native)

## Snapshot
Petu is a Kotlin Android app built with Jetpack Compose and Hilt. Core flows are meal capture, AI nutrition analysis, meal logging, daily analysis, saved meals, Fitbit sync, and backup/restore.

## Tech stack
- UI: Jetpack Compose + Navigation Compose
- DI: Hilt
- Persistence: Room + DataStore + EncryptedSharedPreferences
- Networking: Ktor clients for Gemini, OpenAI, Fitbit
- Device APIs: CameraX, Android URI/document APIs

## Module map
- `ui/`
  - `home`: app home
  - `capture`: camera/gallery/text-entry intake
  - `analysis`: AI result view/edit/save/delete
  - `saved_meals`: meal presets and relog
  - `settings`: theme, model selection, backup/restore, Fitbit connect
  - `fitbit`: auth callback activity/viewmodel
  - `navigation`: route definitions and nav host
- `domain/`
  - `repository`: service contracts (meal logging, analyzers, preferences, fitbit)
  - `service`: backup and fitbit orchestration
  - `factory`: analyzer selection
- `data/`
  - `repository_impl`: API/storage implementations
  - `local`: Room entities/DAOs/converters
  - `remote`: DTOs for Gemini/OpenAI/Fitbit
  - `preferences`: app theme settings
- `core/`
  - `di`: dependency graph
  - `model`: nutrient structures
  - `util`: permission/image/result helpers

## Runtime architecture notes
- ViewModels contain significant orchestration (network, mapping, persistence side effects).
- Analyzer selection is dynamic via model ID and `AnalyzerFactory`.
- Nutrient list is normalized by fixed app-side nutrient catalog.
- Auto-backup and Fitbit sync are triggered from save/update/delete flows.

## Known migration constraints
- Android-coupled APIs are spread across UI + repositories + services.
- Navigation passes URL-encoded payloads/JSON in route args.
- OAuth callback flow is Activity/deep-link specific.
- Test suite is currently minimal; migration requires stronger automation.
