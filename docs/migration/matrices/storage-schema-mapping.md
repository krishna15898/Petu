# Storage Schema Mapping (Android Room -> RN Data Layer)

## Purpose
Define the canonical mapping from current Android Room entities to the RN persistence schema so implementation work can proceed without re-deciding field semantics.

## Source of truth reviewed
- `LoggedMeal`, `SavedMeal`, `NutritionTarget` Room models.
- `AppBackup` backup wrapper used for export/import.

## Entity mapping

### 1) Logged meals
| Android source (`logged_meals`) | Type | RN target collection/table | RN type | Notes |
|---|---|---|---|---|
| `id` | `Long` | `meal_logs.legacy_id` | `number \| null` | Preserve Android numeric ID for backup/import compatibility. |
| `id` (derived) | — | `meal_logs.id` | `string` | RN runtime primary ID (UUID). Generate on import/create. |
| `foodName` | `String` | `meal_logs.food_name` | `string` | Required. |
| `imageFileName` | `String?` | `meal_logs.image_file_name` | `string \| null` | Optional image reference only; no embedded binary data. |
| `timestamp` | `Long` (epoch ms) | `meal_logs.logged_at_epoch_ms` | `number` | Canonical persisted timestamp format in RN DB. |
| `timestamp` (derived) | — | `meal_logs.logged_at_iso` | `string` | Optional computed/read-model only for UI/network layers. |
| `nutrients` | `List<NutrientDetail>` | `meal_logs_nutrients` | normalized rows | Store one row per nutrient for queryability and parity checks. |
| `fitbitLogId` | `Long?` | `meal_logs.fitbit_log_id` | `number \| null` | Used for update/delete sync with Fitbit. |

### 2) Saved meals
| Android source (`saved_meals`) | Type | RN target collection/table | RN type | Notes |
|---|---|---|---|---|
| `id` | `Int` | `saved_meals.legacy_id` | `number \| null` | Preserve to support legacy references in imports. |
| `id` (derived) | — | `saved_meals.id` | `string` | RN runtime primary ID (UUID). |
| `name` | `String` | `saved_meals.name` | `string` | Required. |
| `imageUrl` | `String?` | `saved_meals.image_uri` | `string \| null` | Keep nullable; URI format normalized in adapter. |
| `nutrients` | `List<NutrientDetail>` | `saved_meals_nutrients` | normalized rows | Same nutrient schema as logged meals. |
| `calories` | `Double` | `saved_meals.calories` | `number` | Keep denormalized summaries for list rendering/sorting parity. |
| `protein` | `Double` | `saved_meals.protein` | `number` |  |
| `carbs` | `Double` | `saved_meals.carbs` | `number` |  |
| `fat` | `Double` | `saved_meals.fat` | `number` |  |

### 3) Nutrition targets
| Android source (`nutrition_targets`) | Type | RN target collection/table | RN type | Notes |
|---|---|---|---|---|
| `name` | `String` (PK) | `nutrition_targets.name` | `string` | Keep as stable key for parity with existing target definitions. |
| `targetAmount` | `Double` | `nutrition_targets.target_amount` | `number` | Required. |

### 4) Backup bundle interoperability
| Android V1 backup key | Current type | RN import behavior | RN export behavior |
|---|---|---|---|
| `meals[].id` | numeric | Preserve in `legacy_id`; generate RN UUID `id`. | Export in V1 shape uses numeric ID when writing compatibility bundle. |
| `meals[].timestamp` | numeric epoch ms | Persist as `logged_at_epoch_ms`; derive ISO string in app layer only. | Export as numeric epoch ms for V1 compatibility. |
| `savedMeals[].id` | numeric | Preserve in `legacy_id`; generate RN UUID `id`. | Export numeric ID in V1 compatibility mode. |
| `userModelSelection` | string (may be legacy model ID) | Run legacy-ID migration map before validation. | Export canonical ID after migration pass. |

## Transform policy
1. **Import pipeline:** parse V1 payload -> validate V1 numeric types -> map to RN normalized schema -> generate UUIDs where needed.
2. **Runtime usage:** app logic reads UUID-based IDs; legacy numeric IDs stay available only for compatibility/traceability.
3. **Export pipeline:** support two modes:
   - `compat-v1`: numeric IDs/timestamps matching Android backup expectations.
   - `rn-native-v2` (future): UUID-based IDs and explicit schema version key.

## Open implementation notes
- Add deterministic UUID strategy for test fixtures (seeded generator).
- Add index recommendations during implementation (`meal_logs.logged_at_epoch_ms`, `meal_logs.fitbit_log_id`, nutrient foreign keys).
- Final table naming can change during implementation, but mapping semantics above are the contract.
