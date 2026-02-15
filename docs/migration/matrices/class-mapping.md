# Class Mapping Matrix (Android -> RN Target)

| Current Kotlin class/module | Responsibility | RN target location | Classification |
|---|---|---|---|
| `ui/analysis/AnalysisViewModel` | Analyze/edit/save/update/delete orchestration | `features/analysis/useAnalysisController.ts` | adapter-needed |
| `ui/capture/TextInputViewModel` | Text analysis orchestration | `features/capture/useTextAnalyze.ts` | portable (logic) |
| `ui/analysis/DailyAnalysisViewModel` | Date-driven summary and totals | `features/log/useDailySummary.ts` | portable (logic) |
| `domain/factory/AnalyzerFactory` | Select analyzer by model ID | `domain/analysis/selectAnalyzer.ts` | portable |
| `data/repository_impl/GeminiAnalyzerImpl` | Gemini adapter | `data/analyzers/geminiAdapter.ts` | adapter-needed |
| `data/repository_impl/OpenAiAnalyzerImpl` | OpenAI adapter | `data/analyzers/openaiAdapter.ts` | adapter-needed |
| `data/repository_impl/RoomMealLoggerImpl` | Meal persistence adapter | `data/repositories/mealRepository.ts` | adapter-needed |
| `data/repository_impl/RoomNutritionTargetRepositoryImpl` | Target persistence adapter | `data/repositories/targetRepository.ts` | adapter-needed |
| `domain/service/AutoBackupService` | Auto backup trigger and write | `domain/backup/autoBackupOrchestrator.ts` | adapter-needed |
| `data/repository_impl/FitbitAuthRepositoryImpl` | OAuth tokens + Fitbit API | `data/fitbit/fitbitService.ts` | adapter-needed |
| `ui/fitbit/FitbitAuthActivity` | Android callback/deep-link entry | `platform/deeplink/fitbitCallbackHandler.ts` | android-only |
| `data/repository_impl/InternalStorageImagePersistorImpl` | Save bitmap to app storage | `platform/files/imageStore.ts` | adapter-needed |
| `data/local/db/*` | Room DAOs/entities | `data/local/*` (RN DB schema/adapters) | adapter-needed |
| `ui/navigation/AppNavHost` | Route graph and arg passing | `app/navigation/*` | adapter-needed |

## Legend
- `portable`: logic can move with minimal changes.
- `adapter-needed`: logic survives but platform IO boundary must be replaced.
- `android-only`: replaced entirely by RN platform abstraction.
