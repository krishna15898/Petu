# Data Lifecycle, Storage, and Backup Policy (RN)

## Purpose
Define platform decisions for image storage, secure token storage, and backup versioning/compatibility so Epic 3 implementation can proceed with testable contracts.

## 1) Image storage strategy (Android + iOS)

### Storage scope
- Persist meal images in app-private storage only.
- Do not embed image binary in database rows or backup payloads.
- Persist only logical image reference values in meal records (`image_file_name` / URI alias).

### Naming convention
- File name format: `meal_<uuid>_<epochMs>.jpg`.
- Optional derivative thumbnails: `meal_<uuid>_<epochMs>_thumb.jpg`.
- Disallow user-provided filenames in persisted paths.

### Directory layout (logical)
- `images/meals/original/`
- `images/meals/thumbs/`
- `images/tmp/import/` (auto-clean on successful import)

### Retention rules
- Deleting a meal should enqueue image file cleanup.
- Backup import with `replace-all` should orphan-scan and remove unreferenced files after commit.
- Failed import must not delete pre-existing images.

### Contract requirements
- Image store adapter API:
  - `saveMealImage(sourceUri) -> imageRef`
  - `deleteMealImage(imageRef)`
  - `resolveMealImagePath(imageRef) -> localUri`
  - `garbageCollectUnreferenced(usedRefs[])`

## 2) Secure storage strategy for secrets/tokens

### Data classes requiring secure storage
- Fitbit access token
- Fitbit refresh token
- Token expiry metadata
- OAuth PKCE verifier/state (short-lived)

### Policy
- Store secrets in OS-backed secure keystore/keychain wrapper (not plain AsyncStorage).
- Keep non-sensitive preferences in standard app preferences storage.
- On logout/disconnect, clear secure token records and related in-memory session cache.

### Contract requirements
- Secure auth store API:
  - `readSession()`
  - `writeSession(session)`
  - `clearSession()`
  - `readPkceState()` / `writePkceState()` / `clearPkceState()`

### Failure handling
- If secure storage is unavailable/corrupted, force re-auth and show recoverable session-expired UX.
- Never silently downgrade secrets to non-secure storage.

## 3) Backup versioning and compatibility guarantees

### Supported versions
- `backupVersion = 1` (legacy Android-compatible shape)
- `backupVersion = 2` (planned RN-native shape; UUID-first)

### Compatibility guarantees
1. RN import must support V1 backups produced by current Android app.
2. RN export default remains `compat-v1` until V2 importer/exporter is fully validated.
3. V2 export is feature-flagged until parity tests and migration tests pass.

### Versioned transform rules
- V1 -> RN runtime:
  - Preserve legacy numeric IDs in `legacy_id` fields.
  - Generate RN UUID primary IDs.
  - Preserve numeric epoch timestamp as canonical persisted value.
- RN runtime -> V1 export:
  - Emit numeric-compatible IDs/timestamps for legacy fields.
  - Emit canonical model ID after legacy-model migration map pass.

### Import modes and conflict behavior
- `replace-all` (default): transactional replace of meals/saved meals/targets/preferences after payload validation.
- `merge` (future): out-of-scope for first RN parity release.

### Corruption handling
- Validation failures abort the import transaction.
- Pre-import snapshot/rollback metadata is required before applying `replace-all`.
- Emit structured import report: `validated`, `applied`, `skipped`, `errors`.

## 4) Implementation exit criteria for Epic 3 tasks
- Image adapter implemented with cleanup behavior and tests.
- Secure token adapter implemented with re-auth fallback behavior and tests.
- Version-aware backup importer/exporter implemented with V1 fixture compatibility tests.
- Replace-all import behavior verified with rollback test scenario.
