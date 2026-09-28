# Feature Spec — Nutrition (`:feature:nutrition`)

A **move-and-rewire**, not a redesign: user-visible behavior is unchanged. The work
is relocating today's code into the module structure, swapping the seams
(`AnalyzerFactory` → `LlmService`, `kotlin.Result` → `AppResult`, string routes →
type-safe routes), and paying down known debt in the moved code.

## Move map

| Today (`app/src/main/java/com/example/petu/`) | Destination |
|---|---|
| `core/model/NutritionData.kt`, `NutrientDetail.kt`, `NutrientList.kt` | `:feature:nutrition` `domain/model` |
| `domain/repository/{MealLogger, NutritionTargetRepository, ImagePersistor, ImageProcessor, ImageCaptureProvider}.kt` | `:feature:nutrition` `domain` |
| `domain/repository/NutritionAnalyzer.kt`, `domain/factory/AnalyzerFactory.kt`, `domain/model/AnalysisEngine.kt` | **deleted** — replaced by `:core:ai` tasks (`LlmTask`, `ModelCatalog`) |
| `data/local/db/*` (AppDatabase, DAOs, converter), `data/local/model/{LoggedMeal, SavedMeal, NutritionTarget}.kt` | `:feature:nutrition` `data/db` (DB file name stays `petu_database`) |
| `data/repository_impl/{RoomMealLoggerImpl, RoomNutritionTargetRepositoryImpl, InternalStorageImagePersistorImpl, DefaultImageProcessorImpl, CameraXImageCaptureProviderImpl}.kt` | `:feature:nutrition` `data` |
| `data/repository_impl/{GeminiAnalyzerImpl, OpenAiAnalyzerImpl, LocalLlmAnalyzerImpl}.kt`, `data/remote/dto/*`, `openai_dto/*` | ported into `:core:ai` providers; `ParsedNutritionResponse` stays in nutrition (it's the task output type) |
| `ui/{analysis, capture, log, saved_meals}` + `ui/settings/{NutritionTargets*, TargetSetting*}` | `:feature:nutrition` `ui/*` |
| `ui/fitbit/*`, `data/repository_impl/FitbitAuthRepositoryImpl.kt`, `domain/service/FitbitLogService.kt`, fitbit DTOs | `:core:integrations:fitbit` |
| `domain/service/AutoBackupService.kt`, `ui/settings/ExportImport*` | `:core:backup` (rewritten as engine + nutrition contributor) |
| `ui/theme/*`, `ui/common/*` | `:core:designsystem` / `:core:ui` (stubs deleted) |
| `ui/home/HomeScreen.kt`, `ui/navigation/*`, `ui/settings/SettingsScreen.kt`, `ModelSelectionScreen` | replaced by shell dashboard / registry nav / settings hub / Settings > AI |

Deleted outright (dead code): `LogScreen.kt` (unregistered; `DailyAnalysisScreen` is
the real log), `LogListItem.kt` stub, `CaptureViewModel` stub,
`ProcessAndAnalyzeImageUseCase` placeholder, `ServiceModule`/`AppModule` commented
scaffolds, `BaseViewModel`/`UiState` stubs, `ResultWrapper`.

## MiniApp implementation

- `manifest`: id `nutrition`, entry route `NutritionHomeRoute` (the capture/log hub —
  today's HomeScreen content minus the shell chrome).
- `dashboardCard`: today's calories vs. target + "Log a meal" action (data from
  `LoggedMealDao.getMealsForDay` + targets).
- `settingsEntries`: empty — Daily Nutrition Targets, Favourite meals, and Connect to
  Fitbit live in Nutrition's own `NutritionSettingsScreen` (reached via a gear icon
  on `DailyAnalysisScreen`), not the shell's Settings hub. Matches every other
  mini-app's `settingsEntries` (see `PeriodMiniApp`).
- `backupContributor`: domain `nutrition` v1 — meals, **saved meals** (new), targets,
  profile prefs (new), plus meal images via `BackupWriteContext.putFile` (new).
- Nav graph: `capture → analysis ⇄ dailyLog`, `savedMeals`, `textInput`, targets
  screens — converted to `@Serializable` routes; the URL-encoded-JSON argument
  passing (`savedMealJson`, `textResult`) becomes typed route args / shared
  ViewModel state.

## AI rewiring

Four `LlmTask`s (see `03-shared-infra.md` §1 table), prompts centralized in
`NutritionPrompts`. Behavior fixes while rewiring:

- **`compute_targets` returns its own typed schema** instead of smuggling a JSON
  string through `ParsedNutritionResponse.foodName`.
- Nutrient standardization against `Nutrients.allNutrients` stays, as a pure
  function in the nutrition domain layer.
- Online providers switch to native structured output (schema-enforced JSON) —
  strictly fewer parse failures than today's fence-stripping.

## Debt fixed in the move

- `SavedMealsViewModel.logMeal` goes through `FitbitLogService` (persisting the
  returned `fitbitLogId`) and stops injecting `LoggedMealDao` directly.
- `SavedMeal.id: Int` aligned to `Long` (schema migration) for consistency.
- All ViewModels rebased onto `PetuViewModel<S, E>`.

## Acceptance

Existing user flows work byte-for-byte on upgraded installs: capture→analyze→save,
text input, edit-with-AI, favourite meals (stored as `SavedMeal`), daily log, targets (manual + AI), Fitbit
logging, theme, backup (v1 files import; new exports are v2 zips).


## 2026-09-19 nutrition polish

- Nutrient detail/read and manual-edit modes use the same row geometry and number
  formatting; editing only adds a subtle inline highlight.
- The food title is centered and the nutrient list expands into the available
  vertical space, scrolling only when necessary rather than leaving a dead area.
- Daily-target overflow keeps each nutrient's semantic color: the normal target
  bar remains in that color and a darker secondary bar visualizes the amount over
  target.
- Text-created meals render as text-only cards. A missing/nonexistent image file
  never reserves an empty 72dp thumbnail slot.


## 2026-09-22 voice meal entry

- Capture exposes voice as another first-class meal input alongside camera, gallery,
  saved meals, and typed text.
- Petu launches Android's system speech-recognition activity, takes the first
  non-blank transcript, then passes that text unchanged into the existing
  `nutrition.analyze_text` task. There is no separate voice-specific nutrition
  model or duplicate parser.
- This does **not** add Petu's own `RECORD_AUDIO` permission. The system speech
  provider owns microphone capture and may perform recognition on-device or through
  its configured service/cloud. Do not describe voice meal entry as offline unless
  Petu later owns an on-device speech recognizer and can guarantee that property.

## 2026-09-22 durable local text/voice analysis

When `nutrition.analyze_text` resolves to a **downloaded local model**, Analyze no
longer keeps the capture screen waiting for inference:

- typed descriptions and system-speech transcripts immediately create one
  `LoggedMeal` with the original description as its temporary title, empty nutrients,
  `PENDING` status, pinned local model id, original text, and a job-generation id;
- Daily Nutrition shows that row immediately with Waiting/Analyzing state and excludes
  its empty nutrients from daily totals;
- a foreground WorkManager job runs the pinned model, normalizes the result, updates
  that same meal, syncs Fitbit if connected, and posts kcal/protein/carbs/fat in a
  completion notification when notification permission is available;
- terminal failure leaves the meal visible with Retry. Retry creates a new job
  generation so an older worker cannot overwrite the later attempt;
- pending/running/failed analysis metadata is part of the normal meal backup payload.
  Restore requeues it; the model binary itself is still not backed up.

If the resolved model is online, text analysis keeps the existing synchronous
Nutrients-preview flow. Photo analysis is **not** queued into local work: today's
local catalog is text-only, so choosing a photo with a local model shows an
actionable card telling the user to use text/voice or select a vision-capable online
model. Favourite meals are already structured data and never run through AI just to
log them.

## 2026-09-22 capture + local-AI quality rules

- Camera permission is optional for meal logging. If it is absent, Capture still
  offers an inline text description field plus large **Take a photo** and
  **Upload from gallery** actions; the system gallery picker remains usable without
  granting camera access.
- AI nutrient output is normalized before display/storage: only canonical
  `Nutrients.allNutrients` rows survive, common aliases are canonicalized, unknown
  schema-label rows such as `name` are dropped, missing nutrients are filled with
  zero using canonical units, and obviously under-reported calories are raised to at
  least the energy implied by returned protein/carbohydrates/fat. Meal detail/edit
  drafts also reapply the canonical unit for known nutrients, so historical verbose
  model strings such as "milligrams" cannot wrap through the narrow unit column; the
  unit label itself is single-line.
- Nutrition prompts include explicit portion/calorie calibration and the 4/4/9
  macro-energy sanity check because tiny local text models otherwise tend to return
  placeholder-like round values.
- The meal detail footer keeps **Change date** and **Save/Update meal** as equal,
  adjacent centered pill actions.
