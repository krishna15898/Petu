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
- `settingsEntries`: "Nutrition settings" links from the shell Settings page to
  `NutritionSettingsScreen`. Daily Nutrition Targets, Favourite meals, and Connect
  to Fitbit live on that separate page, also reached via the gear icon on
  `DailyAnalysisScreen`.
- `backupContributor`: domain `nutrition` v1 — meals, **saved meals** (new), targets,
  profile prefs (new), plus meal images via `BackupWriteContext.putFile` (new).
- Nav graph: `capture → analysis ⇄ dailyLog`, `savedMeals`, `textInput`, targets
  screens — converted to `@Serializable` routes; the URL-encoded-JSON argument
  passing (`savedMealJson`, `textResult`) becomes typed route args / shared
  ViewModel state.

## AI rewiring

AI models use the global selection and pinned meal-analysis queue. ChatGPT in
settings uses API keys; account sign-in was removed from UI (ADR-011). Existing or
restored account selections require an explicit change, never automatic API billing.
All errors fail immediately and retain saved input/error for user Retry. Import
preserves failed state while assigning fresh generations; only pending/interrupted
jobs resume automatically. Photo input requires a model with implemented image support.
Fitbit errors keep local meal changes and show sync guidance; expiry is checked
before a later user attempt, without replaying a failed API request. A failed Fitbit deletion keeps the meal and its Fitbit log ID
for another explicit Delete; reconnect is required if the saved link lacks credentials.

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

## 2026-10-02 durable background meal analysis

AI meal capture no longer blocks on the selected provider. Typed descriptions,
system-speech transcripts, camera photos, and gallery photos all persist a pending
`LoggedMeal` first and return to Daily Nutrition immediately:

- the exact selected model id and an opaque job-generation id are pinned on the meal;
- text/voice retains the original description while pending; photos are copied to
  app-private storage before the job is queued;
- Daily Nutrition renders Waiting/Analyzing state immediately and excludes empty
  nutrients from totals until the same row is updated;
- foreground WorkManager executes the pinned model, whether it is local or online,
  normalizes the result, updates the existing row, syncs Fitbit, and posts completion
  macros when notifications are allowed;
- deleting a pending/running/failed meal requires confirmation; deletion cancels
  its unique work and the
  worker checks the generation/row again before writing, so a late result cannot
  resurrect a deleted meal;
- failed jobs remain visible with an aligned, themed Retry button and refresh icon,
  which creates a new generation;
- notification taps read the current database state: pending/running/failed meals
  open today's Daily Nutrition, even if another date was previously selected.
  Completed meals open Nutrients with the saved values; missing/empty meals return
  to today rather than displaying an empty editor;
- backup carries pending status/input/model/job metadata and restore requeues it.
  Model binaries themselves are never backed up.

Photo capture requires a vision-capable model. Native Gemma 4 E2B supports text
and image; other local entries are text-only. Capture observes the current selection,
unbinds the camera and disables camera/gallery actions for text-only models, while
retaining text, voice and favourite meals. Queue/service/worker guards also reject
unsupported photos without discarding them or changing providers. Native Gemma
photo accuracy, memory and latency still require physical-device acceptance.
Favourite meals are structured data and bypass AI entirely.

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
