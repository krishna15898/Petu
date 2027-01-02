# Data & Backup Strategy

## Publication identity and transfer

Current source packages, module namespaces and the installed application ID use
`com.mrperfectlyfine.petu`. This publication identity is a separate Android app from
previous sideloaded installations. Installing it does not update, read or erase the
previous app's private data. Export an encrypted all-domain backup in the previous
installation, keep that installation and backup until verification, then import the
file into the new app and compare records, photos and settings.

Database files, SQL schemas, preference keys, archive schemas and stable sharing
protocol fields remain unchanged. Local database/schema tests and archive import
coverage apply across the source rename. Device-bound tokens, private sharing keys,
notification/camera permissions and folder grants do not transfer between package
sandboxes. Re-enter provider keys, download selected local models again and grant optional
access in the new installation; set its automatic-backup destination explicitly. Imported sharing records still
follow the existing reapproval/pin rules for a changed device identity. Do not copy
private app files across package sandboxes as a substitute for supported import.
Historical retired-alarm identifiers remain only for intentional cleanup compatibility.

Petu opts out of Android Auto Backup and excludes its app storage from the
Android 12+ cloud and device-to-device transfer rules. Move records with a
password-encrypted export from **Backup & Restore** and import it on the new
installation.

## Databases: one Room DB per mini-app (decision #2, ADR-002)

| Mini-app | DB file | Notes |
|---|---|---|
| Nutrition | `petu_database` | **Keeps the existing file name** so current installs keep their data through the refactor. The original entities/DAOs move to `:feature:nutrition` unchanged (`LoggedMeal`, `SavedMeal`, `NutritionTarget`, `NutrientListConverter`). |
| Finance | `finance_database` | Ledger, split queues/receipts and the retained physical `saved_people` table. |
| Period Tracker | `period_database` | Shipped — see `04-feature-specs/period-tracker.md`. |

Rationale: independent schema versions and migrations per app (no lockstep global
version bump), clean per-app backup contributors, stronger isolation for financial
data, and no cross-app SQL joins are needed anywhere.

People is common functionality owned by `:core:sharing`, including `SavedPerson`,
`PeopleDao` and `PeopleRepository`. Its existing `saved_people` table remains in
the Finance database to preserve installed rows, private nicknames and public-key
pins without a second-store migration. The app binds the neutral DAO from the
singleton Finance database; common code has no Finance dependency. Split ledger,
outbox and receipt updates remain atomic within that same database.

`:core:database` provides the shared infra, not schemas:

```kotlin
// :core:database
inline fun <reified T : RoomDatabase> Context.buildPetuDatabase(
    name: String,
    vararg migrations: Migration,
): T = Room.databaseBuilder(this, T::class.java, name)
    .addMigrations(*migrations)
    .build()
```

Persistence invariants:

- **Drop `fallbackToDestructiveMigration()`** — real `Migration`s from nutrition DB
  v5 onward. New DBs start at v1 with migrations from day one.
- **`exportSchema = true`** with schema JSON committed per module, enabling Room's
  migration tests.

**Encryption for finance data:** rely on Android file-based encryption (min SDK 29 ⇒
always on) plus the local-first AI policy, and do *not* add SQLCipher in v1. The
threat SQLCipher adds protection against (extraction from an unlocked, rooted device)
is out of scope for a personal-finance tracker whose data never leaves the device;
the cost (native lib size, cursor perf, backup complexity) is real. Revisit if the
app ever syncs. Recorded in ADR-002.

## Preferences: DataStore per feature

Today one DataStore file (`"settings"`) mixes shell concerns (theme, selected model)
with nutrition concerns (weight/height/age/gender/activity/goal) and backup settings.

Target layout:

| File | Owner | Keys |
|---|---|---|
| `settings` (existing) | shell / `:core:datastore` | `theme`, backup settings (`auto_backup_enabled`, `backup_folder_uri`; legacy `override_backup` is ignored) — **plus, frozen in place, the legacy nutrition profile keys** |
| `ai` | `:core:ai` | per-task model overrides, default model id, `finance_online_llm_allowed` (the decision-#3 toggle), local-model states |
| `finance` / `period` | each feature | feature preferences |

Migration approach for the legacy keys: **don't move bytes, move access.** The
nutrition profile keys stay physically in the `settings` file; `:feature:nutrition`
reads them through a feature-scoped `NutritionPreferences` wrapper handed a
namespaced view by `:core:datastore`. This avoids a one-shot key-migration step that
could lose data, at the cost of one documented wart. The old `selected_model_id` key
is read once by `:core:ai` to seed the new `ai` store, then ignored.

`:core:datastore` exposes a factory so features never declare their own
`preferencesDataStore` delegates (which would risk file-name collisions):

```kotlin
class DataStoreFactory @Inject constructor(@ApplicationContext ctx: Context) {
    fun forFeature(name: String): DataStore<Preferences> // memoized per name
}
```

## Backup v2 (ADR-006)

### What's wrong with v1

`AppBackup` (backupVersion **written but never checked**) covers only logged meals,
targets, and the selected-model string. It omits saved meals, meal images, the
nutrition profile prefs, and obviously has no concept of other apps. Import is a
destructive replace-all. Export/import logic is split between
`ExportImportViewModel` and `AutoBackupService` with duplicated envelope code.

### Versioned ZIP archive and per-app contributors

The contract (in `:core:miniapp`, not `:core:backup` — see the note in
`01-mini-app-contract.md` for why; `:core:backup` holds only the engine that
consumes it), implemented by each feature:

```kotlin
interface BackupContributor {
    /** Must equal the mini-app id; becomes the domain key in the envelope. */
    val domain: String
    /** Version of THIS domain's payload schema. */
    val version: Int

    suspend fun export(ctx: BackupWriteContext): JsonElement
    suspend fun import(payload: JsonElement, payloadVersion: Int, ctx: BackupReadContext)
}

/** Lets contributors add binary files (meal images, receipts) to the archive. */
interface BackupWriteContext { suspend fun putFile(relativePath: String, source: File) }
interface BackupReadContext {
    val isRollback: Boolean get() = false
    suspend fun getFile(relativePath: String): File?
}

/** Optional: recognize + migrate this contributor's slice of a legacy v1 (bare JSON,
 *  no formatVersion) backup file. The engine offers the raw root object to every
 *  contributor that implements this until one returns true. */
interface LegacyV1BackupImporter {
    suspend fun tryImportLegacyV1(root: JsonObject, ctx: BackupReadContext): Boolean
}
```

Archive layout (inside the password-encrypted `.petu` file):

```
backup.json
payloads/
  finance.json          (format 3: large domain record payloads)
files/
  nutrition/images/<imageFileName>.jpg
  finance/...           (future: receipts)
```

The `nutrition/`/`finance/` prefix is added automatically by `BackupEngine` (it wraps
each contributor's `BackupWriteContext`/`BackupReadContext` in a domain-scoped
decorator) - a contributor just calls `ctx.putFile("images/x.jpg", file)` with a
plain relative path and can never collide with another domain's files.

Small archives keep the inline format 2 `backup.json` envelope:

```json
{
  "formatVersion": 2,
  "exportDate": "2026-07-05T10:00:00Z",
  "appVersionCode": 12,
  "domains": {
    "shell":     { "version": 1, "data": { "theme": "...", "aiSettings": { "...": "..." } } },
    "nutrition": { "version": 1, "data": { "meals": [], "savedMeals": [], "targets": [], "profile": {} } },
    "finance":   { "version": 1, "data": { "...": "..." } }
  }
}
```

Large record payloads use format 3. A domain either keeps `data` inline or uses
`data: null` plus `dataFile: "payloads/<domain>.json"`, `dataBytes` (UTF-8 byte count)
and `dataSha256` (lowercase SHA-256). The referenced JSON has exactly the same
feature payload/schema as inline data; no records are omitted to fit the envelope.
Only the engine reads/writes `payloads/`; feature file contexts remain scoped to
`files/<domain>/`. Domain schema versions are independent of the archive format.

Export stream-encodes each domain through a bounded private temporary file. Up to
256 KiB per domain and 1 MiB combined remain inline; larger payloads are copied into
the archive one at a time. Compact metadata remains limited to 4 MiB. Record JSON
is limited to 64 MiB per domain and 128 MiB combined. The existing limits of 64
domains, 512 ZIP entries, 128 MiB per file and 1 GiB total extracted files still
apply, including record files in the entry/total bounds. Temporary files are
removed on success, error or cancellation. The next backup or restore operation
also clears abandoned staging and unjournaled rollback files while it holds the
exclusive backup lock. A journaled recovery archive is retained until recovery
finishes. These bounds apply to manual/automatic
exports, user imports and pre-import rollback/recovery snapshots alike.

Import supports inline format 2, format 3 and historical bare JSON. Before any
contributor mutates live state, it validates every record reference: the exact
domain-owned path, exclusive inline/file representation, presence, declared and
actual size, digest and valid JSON. Missing, unreferenced, duplicate, traversal or
oversized entries are rejected. Unknown domains receive the same archive checks
before being discarded. Payloads are decoded one domain at a time. Older app
versions reject format 3 safely; small format 2 exports remain readable by them.

Engine behavior:

- Manual export/import opens, encrypts/decrypts, stages, validates and copies backup
  streams on an IO dispatcher. The ViewModel may expose progress on the main thread,
  but backup ZIP/file work must never block Compose animation/recomposition.
  Encryption and ZIP probes fill their prefixes until complete or EOF, preserve
  all probed plaintext bytes, and tolerate short provider/pipe reads even when
  `available()` reports zero. A zero-progress bulk read is normalized before
  buffering so it cannot be mistaken for EOF.

- **Export**: iterate `MiniAppRegistry` contributors + a built-in `shell` contributor;
  stream the encrypted ZIP through SAF (`ACTION_CREATE_DOCUMENT` for manual export,
  `DocumentFile` tree for automatic backup).
- **Import**: check `formatVersion`. Unknown domains in the file are skipped, including retired mini-apps.
  Their files are path/size validated during staging, then discarded; unknown
  data is not re-exported. Each contributor receives its own `payloadVersion` and
  handles its own domain migrations. Import remains replace-all *per domain*, behind
  the existing confirmation dialog.
- **Legacy v1 import**: if the payload is a bare v1 `AppBackup` JSON (no
  `formatVersion`), the engine synthesizes a v2 envelope — `meals` + `targets` +
  `userModelSelection` route to the nutrition contributor and AI settings. This keeps
  every historical backup importable, which is **required before the applicationId
  rename** (decision #6): the rename's data path is export-zip → install renamed app
  → import-zip, and it must carry images and saved meals, hence the zip format.

### Document-picker lifecycle

Import chooses a file before asking for a password. The command generation is
captured before opening SAF; the selected URI is probed on IO after a brief check
of that generation, reading at most the eight-byte encryption marker. A second
generation check precedes confirmation. Provider open/read/close holds no managed
data lease, so a slow or cancelled provider cannot block an independent restore.
Every selected file
requires replacement confirmation. Encrypted files also require a non-empty
password with no minimum or maximum character count; historical plaintext ZIP/JSON files have no password field.
The probe does not validate the complete archive; validation and replacement start
only after explicit confirmation. Picker or confirmation cancellation imports nothing.
Repeated import taps keep the active picker/probe/confirmation ticket. Cancellation
invalidates a pending probe, so its delayed completion cannot reopen confirmation
or replace a newer picker ticket.

The navigation entry's ViewModel retains the pending import URI, encryption flag,
command generation and password draft across configuration changes. Confirmation
or cancellation clears that ticket. Export retains its passphrase and generation
until the selected or cancelled SAF result consumes them. Its destination opens
only after exclusive snapshot admission and the expected generation check, so a
stale ticket cannot truncate an existing backup. No URI, password or command ticket
is written to SavedState or disk for these flows. A nonsecret screen flag only
records that import was underway: after process recreation without the ViewModel
ticket, Petu refuses a returning picker result or lost confirmation and asks the
owner to start again, choose the file and enter its password if encrypted. It never
substitutes an empty password.

### Import stability and recovery

`BackupStateGate` owns one boundary shared by durable mutations, worker result
commits and nearby publication. Stable operations may run concurrently; export
snapshots and complete imports exclude them. Export takes one exclusive snapshot
across all contributors. Import waits for admitted operations to finish, then
holds exclusive admission through validation, replacement and any rollback.
Contributors may call guarded repositories through structured coroutine children;
that nested work belongs to the same operation. A detached job must acquire its
own admission. External provider calls stay outside stable sections, followed by
fresh generation checks and guarded result commits.

Before the first live replacement, the engine writes and syncs a bounded
pre-import archive in private `filesDir/backup_restore`, then durably records its
safe filename. This internal journal is excluded from exported archives. Any
failure after replacement triggers rollback; cancellation rolls back in an active,
non-cancellable scope and then propagates cancellation. Rollback attempts every
domain even when an earlier domain fails. Domain-scoped `BackupReadContext`
forwards `isRollback = true` for rollback and interrupted-restore recovery, so
contributors restore the staged pre-import state rather than merge new consent or
tombstones. Ordinary user-selected imports keep `isRollback = false`.

A failed preferences commit may already have changed its in-memory marker. The
gate retains the validated archive reference until marker removal is confirmed.
If initially recording the marker fails before any contributor changes, it tries
to clear that uncertain marker: verified cleanup leaves the original data active;
failed cleanup keeps the pre-import journal and recovery pause. Clearing failures
never delete the archive needed by a later explicit recovery.

The journal is removed only after successful import or complete rollback. An
unfinished or failed rollback retains the journal and `recoveryRequired` across
process restart, blocking editing, export and sharing until recovery succeeds.
After a process interruption, the shell asks the owner before restoring previous
data and keeps the recovery prompt open; it never replays automatically on startup.
`BackupEngine.recoverInterruptedRestore` runs only after the explicit Recover
previous data action, under the same exclusive boundary. In-process import failure
or cancellation still rolls back automatically before returning. No
network delivery or provider operation retries automatically as a result of
import or recovery.

A user command captures `captureCommandGeneration()` synchronously before its
coroutine or document picker starts. Capture rejects unstable state; admission
checks the captured generation after waiting. `withCommandGeneration` propagates
this fence without holding a lease across provider calls. The monotonic generation
survives restart and makes queued pre-import commands fail with
`BackupStaleCommandException`, retaining input for review. `BackupStateException`
should be handled at action boundaries; cancellation is always propagated. Manual
export/import and queued explicit automatic-backup Retry accept the same expected
generation. Worker status/error commits must pass their generation check before
changing durable state.

### Fixes folded in

- Version checking on import (v1 never did).
- Saved meals, images, nutrition profile, and shell settings included.
- Auto-backup triggers move from scattered ViewModel calls to a debounced
  `AutoBackupScheduler` in `:core:backup` that any contributor can poke
  (`scheduler.requestBackup()`), executed via WorkManager instead of fire-and-forget
  coroutines.
- Fitbit OAuth tokens are deliberately **excluded** from backups (they're
  device-scoped secrets; re-auth after restore).


## Complete-state coverage

Backup is a **cross-cutting persistence contract**, not a feature that is finished
once a contributor exists. Any newly persisted user state must be added to export
and import in the same change, and successful mutations must request the debounced
automatic backup so the configured backup file converges to current app state.

Saved people retain one portable authority: the existing `finance.savedPeople`
field at Finance backup version 9. The Finance contributor delegates that slice
to the common People repository within its database transaction. There is no new
sharing domain or duplicate Period copy, so old archives follow the same import
path. The engine restores the profile owner first, independent of Home ordering. Domain-specific Period sharing state
belongs to Period's contributor; Finance split outbox/receipts remain Finance-owned.

Period version 2 includes both personal records and partner protocol state. Normal
same-device import preserves current consent, revocation and replay receipts; a
different installation disconnects links and blocks delivery while retaining
historical rows. Internal rollback restores the exact staged personal and partner
state, with no consent merge.

Current coverage:

| Domain | Backed up |
|---|---|
| Shell | accent theme, AI model selections and custom prompt instructions, profile name/photo, nearby-sharing preference, Home widget sizes/order/visibility and mini-app shortcut order |
| Nutrition | logged meals (including pending local-analysis input/status/model/job generation), saved meals, targets, target-setting profile, referenced meal images |
| Finance / Spends | accounts and transactions (including pending local-enrichment status/model/job generation), original captured messages, category rules, capture consent, saved people, pending split outbox, delivered/received receipts, and settlement history |
| Period | personal cycle/symptom rows and length overrides; partner links/key and stream bindings, received records/delete tombstones, sent-record/error state, ordered outbox/statuses and digest receipts |

Finance backup v18 includes added and hidden spend categories. Earlier backups restore the default picker plus custom labels from their transactions.

Finance backup v17 adds settlement history from the Finance Room v16 table.
Each batch retains its friend and original share breakdown. Group IDs keep the
settlement attached when restored ledger row IDs differ. Older backups default
to empty settlement history. Import validates the per-share amounts against
preceding settlement batches and applies history in the same transaction as
the ledger. Recovery restores the staged history.

Deliberate exclusions are device-bound or re-creatable rather than user content:
provider/API secrets and Google Health account bindings (plus legacy Fitbit OAuth tokens), the backup password and persisted SAF
folder permission, the nearby-sharing private identity key, downloaded local-model
binaries, temporary download parts, caches, and derived indexes. The selected local
model id *is* backed up; the model file is re-downloaded after restore.

Shell backup v6 stores custom AI prompts by task ID and built-in base version.
Restoring an older archive uses the current built-in prompts. Built-in
instructions and required response formats ship with the app.

Shell backup v5 stores Home customizations. Older archives restore the default
Home layout. Widget visibility and size are distinct from shortcut order, so
hiding a widget never removes its app shortcut.

Shell backup v4 adds optional `useSameModelForAll` and `miniAppModelIds`. Import
validates app IDs and nonblank model IDs before any writes; retired model IDs are
preserved for explicit replacement. AI preference replacement is atomic. Older
shell/v1 archives restore shared-model mode and clear per-app choices so device
preferences cannot leak into a restored backup.

Nutrition database v12 and backup v7 preserve original descriptions, voice
transcripts and favourite details for later AI edits alongside the current meal.
Original meal photos use the existing image references and backup files. Older
records and backups default to the source information they already contain.

Nutrition database v11 adds nullable `googleHealthLogName`,
`googleHealthWriteState` and `googleHealthOperationName`, plus the device-local
`google_health_meal_deletions` string-resource outbox. The device-only
`google_health_uploads` journal commits the original upload name/time/account with
create admission, so an uncertain response survives even after local deletion.
Settings exposes orphaned unconfirmed uploads for explicit food-log review; no
worker replays these creates. Confirmed results or explicit review retire entries. The historical numeric
`fitbitLogId`, old cleanup table and sync-error/attempt columns remain compatible.
Nutrition backup v6 carries account-bound resource names and unconfirmed-write
markers while excluding Google account credentials and all cleanup work. Import
validates resource shape before mutations and never replays failed/uncertain sync.
A restored resource can only be deleted after connecting its original Health account.
Ordinary edits preserve remote links and in-flight write markers; dedicated guarded
commits alone clear confirmed deletion/create state. Legacy IDs require explicit
remote-copy review rather than guessed ID conversion. Current sync behavior is owned
by [Nutrition](04-feature-specs/nutrition.md#ai-and-retained-google-health-implementation).

Nutrition database v9 and backup v4 introduced nullable sync errors and attempt
identities; those physical column/JSON names stay compatible. Older archives default
to no error. Import regenerates visible retry attempts and never schedules failed
health sync. Nutrition v7 introduced the historical numeric Fitbit cleanup outbox;
its retained records are upgrade-only and never become new API requests.

Current Google Health deletion commits a canonical resource to a device-local
outbox in the same transaction as local meal removal. Startup schedules unique
bounded cleanup work; one initial attempt plus three retries is persisted across
process stops. Final failure first commits a delivery receipt, then retires its
outbox entry. Receipt-write failure retains the last handle without a fifth
request. The foreground consumer shows the warning before acknowledging it. The
physical `fitbit_cleanup_feedback` receipt namespace is retained to preserve old
unseen notices. It may repeat presentation after a crash, never a network deletion.
Cleanup work and upload journals are excluded from archives and auto-backup
triggers; local meal/visible write-state changes still request normal backup.
Confirmed upload results attach only their link or enter cleanup if the source row
was deleted/superseded. Restore generations prevent attachment to imported/reused
rows. Ordinary edits cannot discard remote links or unconfirmed-create markers.

The first-run walkthrough completion flag lives in the installation-local
walkthrough DataStore. It survives process restarts but is deliberately excluded
from portable archives and automatic-backup triggers: importing records does not
reset a receiving device’s introduction or copy another installation’s choice.
Settings can replay the walkthrough without changing that flag.

The shell_navigation DataStore retains the most recently opened visible mini-app
for the center dock on Home and Settings. It is an installation-local navigation
cache, excluded from portable archives and automatic-backup triggers. Import does
not replace it; invalid or retired app IDs are ignored by the shell.

AI run durations are a derived **device performance cache**, not portable user data.
The ai_run_timings DataStore contains model/task IDs, elapsed milliseconds and result
status only. It survives normal app/process restarts and is excluded from every
contributor payload; importing a backup keeps the receiving device's measurements.
It does not trigger automatic backups.

Finance database/backup v15 adds nullable rule account mappings. Migration14→15 preserves existing rules with no mapping; backups carry the chosen account ID alongside accounts. Older rule snapshots default to no mapping; invalid current-rule references reject import before replacement.

Finance backup v16 adds `showCorrectionPrompt`, backed by the
`finance_rule_preferences` DataStore. Automatic correction prompts default on;
opting out is portable user state and requests automatic backup. Restoring a v15
or older archive uses the default enabled prompt. This does not change the Room
schema, existing analysis rules or access to manual rule creation.

Finance v14 retains split receipt revision metadata, including acknowledged removals
with no transaction. Finance database v14 adds its nullable receipt column without
changing existing receipt IDs or digests. It backfills matching latest received
revisions from the ledger. Older-backup imports hydrate both imported receipts and
retained legacy receipts before replacing transactions. Matching imported metadata
also fills retained legacy receipts whose ledger row is already absent, without
replacing their IDs or digests; conflicting known digests reject the import. Older
archives may omit the metadata. Finance v12 includes the optional recurring monthly budget; older archives restore
without a limit. Finance v11 introduced versioned all-app capture consent, tracked-app
package/label/enabled overrides and locally captured notification history within
the last 30 days. Older archives apply the same retention window on import; saved
transactions and source-message snapshots are preserved independently;
older archives use empty overrides and the current installation's finance/SMS defaults.
Legacy capture permission does not grant all-app history: upgrade or import of an
older consent scope pauses listener capture until the user explicitly accepts the
current disclosure in Spends settings. Current-scope consent round-trips normally.

Pending local-AI jobs are durable **domain state**, while WorkManager executions are
disposable scheduling state. Backups carry the source row's pending/running/failed
status, exact local model id, original text needed to rerun, and opaque job-generation
id. After import the owning contributor requeues pending work. A worker must match the
row's current generation before applying output; this prevents a pre-import worker
with a reused numeric row id from writing into restored data. Local-model binaries
remain deliberately excluded, so a restored job needs its pinned model downloaded on
that installation before it can complete.

The random profile UUID travels in the existing Finance `ownerDeviceId` field.
Restore that contributor first so all apps see the same owner. Existing backups
with this field keep their identity across phone changes, including split edits
and settlement groups. Older archives without it keep the destination profile
and rebind queued splits. Names and photos never establish identity.

Android Keystore keys stay on each phone. Disable nearby sharing on the old
phone, approve the replacement key on the other person's phone and retry pending
splits. The backup is a snapshot. It cannot revoke or update an offline copy.
Period compares the original installation UUID separately (legacy archives use
the link's local UUID) and requires a fresh invitation on a new phone.
Delivered receipts/tombstones
remain the replay authority during ordinary imports so restore cannot duplicate a
previously accepted split. Internal rollback and interrupted-import recovery restore
the staged outbox statuses, retry metadata and exact receipt set instead. A delivery
status or receipt from the unsuccessful import must not suppress a previously pending
split or survive recovery.

The standing implementation rule is in root `AGENTS.md`: new Room/DataStore/file
state, its backup payload/import path, an auto-backup trigger, and a restore test ship
together.

## Migration and backup invariants

PR #99 reconstructed Nutrition's historical database transitions from repository
history and now supplies explicit v1→2→3→4→5 migrations. Robolectric opens each
historical shape through Room's generated v5 validation, so Nutrition no longer
needs destructive fallback.

Backup import is bounded/path-safe and validates envelope/domain versions before
feature mutation (ADR-006 update). New manual and automatic backups wrap the v2 ZIP
stream in a password-derived AES-256-GCM envelope (`.petu`): PBKDF2-HMAC-SHA256
uses a per-file salt, the password is never embedded in the archive, and the
automatic-backup copy is stored through `:core:security`/KeyVault. Historical
plaintext ZIP/JSON backups remain importable for migration compatibility.

Automatic-backup failures are stored on this device and shown in Backup & Restore
with an explicit Retry backup action. A failure pauses automatic delivery across
restart and later data changes; only Retry backup authorizes another attempt.
Disabling/re-enabling backups or changing the folder retains that pause and error.
The error clears after a successful export. Queued data changes wait for an active
retry so a successful retry can be followed by a current backup. This
folder/delivery-specific error is excluded from the typed backup contributors,
alongside backup folder/password permissions.

Changing folders waits for an active automatic export to finish. Once you choose
a folder, Petu finishes the change and requests an automatic backup even if
you leave Backup & Restore. Petu retains access to the previous folder until
the new selection is saved, then releases the previous grant. If saving fails,
Petu releases only the newly acquired access.

Automatic backup settings expose only Enable automatic backups and the selected folder. Every successful automatic backup replaces `petu_auto_backup.petu`, including installations that previously disabled overwrite. Petu Dev uses `petu_preview_auto_backup.petu` so the two installations can safely use the same folder. Write the complete encrypted replacement first; preserve the previous backup if export fails. If the document provider cannot delete or rename, retain the complete replacement rather than losing it. Manual export and restore retain their existing behavior.


Removed mini-app domains are not registered or included in new exports. A regression
restores retained JSON/files from a backup carrying the three retired domains, even
with newer retired payload versions, and verifies a later export omits them. No
retained database schema/version changes are needed for this removal.

Wi-Fi and Bluetooth session and probe failures survive process restart in
device-local preferences outside backups. Bluetooth probe failures use salted
digests. Routes, addresses and ports stay in memory. Radio permissions and discovery state are excluded from archives along
with the nearby private key. The existing saved People archive field and each
domain’s durable queue and receipts retain their current ownership. Restore
pauses both radios and rejects work from the preceding data generation. Restoring
a portable archive does not clear a device-local Wi-Fi failure.

Upgrade cleanup deletes exactly `todo_database`, `notes_database`,
`investments_database` and their sidecars, plus the Investments consent DataStore
and scratch file. This intentionally removes inaccessible retired records; retained
stores and user-selected archives remain intact. A successful deletion requests a
debounced automatic backup of the remaining apps.

### Import password affordance

Encrypted-file confirmation requires a non-empty password before enabling
replacement, matching encrypted exports. Passwords are preserved exactly, including
spaces and Unicode; there is no character-count limit. UI drafts, saved-password
consumers and export/import tickets follow the same rule: no truncation or normalization. The AES-256-GCM format and
PBKDF2 settings remain compatible with historical encrypted backups. Historical plaintext ZIP/JSON
confirmation has no password field. Failed import preserves current data and shows
the existing error; there is no automatic retry.
