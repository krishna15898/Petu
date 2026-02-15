# ViewModel Responsibility Mapping (Android -> RN)

## Purpose
Define how current Android ViewModel responsibilities map to RN query/store/use-case boundaries.

## Mapping table
| Android ViewModel | Current responsibilities | RN target modules | Data ownership |
|---|---|---|---|
| `AnalysisViewModel` | analyze image/text, AI edit prompts, save/update/delete meal, load by mealId | `features/analysis/useAnalysisController`, `domain/analysis/*`, `data/repositories/mealRepository` | analysis transient store + meal repository |
| `TextInputViewModel` | submit text for analysis, handle parsing states/errors | `features/capture/useTextAnalyze` | local mutation state + analysis service |
| `DailyAnalysisViewModel` | aggregate daily totals against targets, load by date | `features/log/useDailySummaryQuery` | React Query cache keyed by date |
| `SavedMealsViewModel` | list/create/delete saved meals, apply saved meal to analysis flow | `features/savedMeals/useSavedMealsQuery`, `useApplySavedMealDraft` | saved meals repository + draft store |
| `SettingsViewModel` | app settings display/actions, fitbit connect status | `features/settings/useSettingsStore`, `features/fitbit/useFitbitSession` | settings store + fitbit session store |
| `ExportImportViewModel` | export backup, import backup, restore preferences/model selection | `features/backup/useBackupTransfer`, `domain/backup/importPipeline` | backup service + import report store |

## Side-effect orchestration boundaries
1. Network/service mutations live in feature hooks and call domain services.
2. Persistence is repository-owned (no direct screen writes).
3. Cross-feature workflows use events/commands, not route payload objects.
4. Screen components remain presentational and derive data via hooks only.

## State-layer policy
- **React Query**: server/network + async persisted reads.
- **Zustand (or equivalent)**: ephemeral UI workflow state (draft IDs, pending edits).
- **Local component state**: form fields/visual toggles.

## Acceptance checklist
- [ ] Every current ViewModel has an RN hook/service owner.
- [ ] No navigation route carries serialized JSON objects.
- [ ] Each side effect has one owner (feature hook or domain service).
- [ ] Query keys and store slices are documented before implementation.
