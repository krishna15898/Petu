# Backup Import Compatibility Plan (Android V1 -> RN)

## Purpose
Define the implementation contract for importing existing Android-exported backup JSON into the RN data model without data loss, while preserving rollback safety.

## Scope
- Input format: Android-compatible V1 backup payload (`AppBackup` shape).
- Import mode: `replace-all` only for RN v1 parity release.
- Out of scope: merge-mode conflict resolution, cross-account cloud sync.

## Source compatibility assumptions
- `meals` is serialized from Android `LoggedMeal` (numeric `id`, numeric epoch `timestamp`).
- `savedMeals` is serialized from Android `SavedMeal` (numeric `id`).
- `nutritionTargets` keyed by nutrient `name`.
- `userModelSelection` may include legacy IDs and must run through legacy model-ID migration map.

## Import pipeline (transactional)
1. **Parse & version gate**
   - Parse JSON and detect backup version.
   - Reject unsupported versions before touching local storage.
2. **Schema validation (V1 rules)**
   - Validate numeric fields (`meal.id`, `meal.timestamp`, `savedMeal.id`).
   - Validate required strings (`foodName`, `name`, target names).
   - Validate nutrient list item shape.
3. **Legacy mapping stage**
   - Convert legacy model IDs to canonical model IDs prior to prefs validation.
4. **Normalization stage**
   - Generate RN UUID IDs for runtime entities.
   - Copy legacy numeric IDs into `legacy_id` fields.
   - Preserve `timestamp` as epoch-ms canonical persistence value.
5. **Pre-commit safety snapshot**
   - Persist local pre-import snapshot metadata (dataset hashes + counts + backup timestamp).
6. **Atomic replace-all write**
   - Replace meals, saved meals, targets, preferences in one transaction.
7. **Post-commit cleanup**
   - Run image orphan cleanup only after successful commit.
8. **Import report output**
   - Emit summary object with `validated`, `applied`, `skipped`, `errors`, `durationMs`.

## Validation rules matrix
| Section | Required | Validation | Failure behavior |
|---|---|---|---|
| `meals` | yes | Array; each meal has numeric `id`, numeric `timestamp`, valid nutrients | Abort import |
| `savedMeals` | yes | Array; each saved meal has numeric `id`, name, nutrients | Abort import |
| `nutritionTargets` | yes | Array/map entries with non-empty `name`, numeric `targetAmount` | Abort import |
| `userModelSelection` | no | If present, map legacy ID then verify in catalog | Fallback to default if still invalid + warning |
| `backupVersion` | no (V1 often absent) | Treat missing as V1; explicit unknown future version -> reject | Abort import |

## Data migration utility requirements
Implement these utilities as standalone pure modules so they can be unit-tested and reused in CLI/dev tools:
1. `parseBackupBundle(rawJson)`
2. `validateBackupV1(parsed)`
3. `migrateLegacyModelId(modelId)`
4. `normalizeV1ToRuntime(v1Bundle)`
5. `buildPreImportSnapshot(currentState)`
6. `applyReplaceAllTransaction(normalizedBundle, snapshot)`
7. `buildImportReport(result)`

## Fixture-based test plan
### Fixture set
- `backup-v1-minimal.json`
- `backup-v1-complete.json`
- `backup-v1-legacy-model-id.json`
- `backup-v1-invalid-meal-timestamp.json`
- `backup-v1-corrupt-nutrients.json`

### Required tests
1. Valid V1 minimal import succeeds and writes UUID runtime IDs + legacy IDs.
2. Valid V1 complete import preserves counts and nutrient totals.
3. Legacy model ID is migrated before model validation.
4. Invalid numeric fields abort transaction and preserve pre-import state.
5. Corrupt nutrient payload aborts with structured error list.
6. Replace-all import triggers orphan image cleanup only on success.

## Observability and UX contract
- UI must display import summary (records applied + warnings).
- Validation failures must show actionable error categories:
  - invalid-format
  - unsupported-version
  - schema-validation
  - transaction-failure
- Keep last 5 import reports in local diagnostics storage for support/debugging.

## Done criteria for this plan
- Import utilities implemented and covered by deterministic tests.
- Fixture suite added to CI contract-test job.
- Replace-all rollback test passing.
- Migration notes updated with final import utility module paths.
