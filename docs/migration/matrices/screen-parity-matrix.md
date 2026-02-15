# Screen Parity Matrix (Android Navigation -> RN Navigation)

## Purpose
Track one-to-one parity from current Android Compose routes to RN screens and define payload/state boundaries for migration.

## Current routes and RN targets
| Android route | Current entry point | RN navigator target | Params over navigation | Shared state/query dependency | Status |
|---|---|---|---|---|---|
| `home` | `HomeScreen` | `RootStack/HomeScreen` | none | none | planned |
| `capture` | `CaptureScreen` | `CaptureStack/CaptureScreen` | none | camera/media permissions service | planned |
| `text_input` | `TextInputScreen` | `CaptureStack/TextInputScreen` | none | analysis mutation hook | planned |
| `analysis` | `AnalysisScreen` | `AnalysisStack/AnalysisScreen` | `mealId?`, `analysisDraftId?` (IDs only) | `analysisStore`, `mealLogRepo`, `draftRepo` | planned |
| `daily_analysis` | `DailyAnalysisScreen` | `LogStack/DailySummaryScreen` | `date?` (ISO date only) | `dailySummaryQuery` | planned |
| `saved_meals` | `SavedMealsScreen` | `SavedMealsStack/SavedMealsScreen` | none | `savedMealsQuery` | planned |
| `settings` | `SettingsScreen` | `SettingsStack/SettingsHomeScreen` | none | prefs query/store | planned |
| `model_selection` | `ModelSelectionScreen` | `SettingsStack/ModelSelectionScreen` | none | model catalog + prefs mutation | planned |
| `nutrition_targets` | `NutritionTargetsScreen` | `SettingsStack/NutritionTargetsScreen` | none | targets query/store | planned |
| `target_setting` | `TargetSettingScreen` | `SettingsStack/TargetSettingScreen` | `targetName?` | targets store | planned |
| `export_import` | `ExportImportScreen` | `SettingsStack/BackupTransferScreen` | none | backup service | planned |

## Payload migration rules
1. Never pass serialized JSON blobs in route params.
2. Pass only scalar IDs and lightweight filters (`mealId`, `date`, `targetName`).
3. Large payloads (analysis result JSON, saved meal objects) must go through store/repository with temporary draft IDs.
4. OAuth callback payloads are handled by platform deep-link handler, then persisted into auth store before navigation.

## Android -> RN gap notes
- Current Android `analysis` route accepts encoded URI, encoded text JSON, and encoded saved meal JSON; RN implementation should replace this with `analysisDraftId` or `mealId` only.
- Current Android flow performs URL encode/decode in navigation layer; RN should confine parsing/serialization to repository boundaries.
- Saved meal -> analysis flow should create a draft record and navigate with its ID.

## Acceptance checklist for Epic 5 migration
- [ ] All RN routes documented with type-safe param definitions.
- [ ] No JSON-string route payloads remain.
- [ ] Each screen has explicit data ownership (query key/store slice).
- [ ] Deep-link table defined for app links + Fitbit OAuth callback.
- [ ] Legacy Android route behavior validated via parity test checklist.
