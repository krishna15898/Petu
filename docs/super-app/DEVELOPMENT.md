# Development guide

## Purpose

Current coding and product invariants. Read only chapters relevant to the change.
Workflow belongs in [SDLC](SDLC.md); verification in [TESTING](../../TESTING.md).

## Module conventions

- New Gradle modules apply the `petu.*` convention plugins from `build-logic/`
  (`petu.android.library`, `petu.android.feature`, `petu.compose`, `petu.hilt`,
  `petu.room`) — don't hand-write plugin/dependency boilerplate that a convention
  plugin already provides.
- **Never hardcode a dependency coordinate or version.** Everything goes through
  `gradle/libs.versions.toml`.
- Dependency direction is one-way: `:feature:*` → `:core:*`, never the reverse;
  `:feature:*` never depends on another `:feature:*`. The root
  `verifyModuleBoundaries` task enforces this in CI; do not weaken it to make a
  dependency convenient.
- Cross-module return types use `AppResult`/`AppError` (`:core:common`). Plain
  `kotlin.Result` is fine *inside* a single module.
- New screens/features use `PetuViewModel<State, Effect>` (`:core:ui`), not a bespoke
  ViewModel base. Compose screens collect long-lived state with
  `collectAsStateWithLifecycle()`.
- Package names such as `domain` and `data` are organizational inside one feature,
  not a promise of a multi-layer Clean Architecture boundary. Do not create DTO/entity
  mapping layers just to satisfy folder names; enforce the boundaries that matter at
  Gradle-module and external-I/O seams.
- Routes are type-safe `@Serializable` classes/objects (`ui/navigation/NavRoutes.kt`),
  not string constants.

### Naming and persistence compatibility

- Use lowercase Gradle module segments and Kotlin packages under
  `com.mrperfectlyfine.petu`, with the feature/core segment matching the owning
  module. Use UpperCamelCase for classes and composable names, lowerCamelCase for
  ordinary functions/properties, and lowercase snake_case for Android resource IDs.
- Use feature-specific names for new database classes, such as `FinanceDatabase`
  and `PeriodDatabase`. Nutrition intentionally retains
  `com.mrperfectlyfine.petu.feature.nutrition.data.db.AppDatabase`, its existing
  Room schema export path and `petu_database` file. Do not rename these merely
  for consistency. Keep historical schemas, migration and backup compatibility;
  any proposed rename requires migration and restore evidence. See
  [Data and backup](02-data-and-backup.md#databases-one-room-db-per-mini-app-decision-2-adr-002).
- Existing persisted identifiers, protocol fields, exported schema paths and
  compatibility aliases are not cosmetic naming cleanup targets.

### Third-party source provenance

Before introducing nontrivial external code or adapted snippets, verify the right
to submit and redistribute them. In the PR identify the affected paths, upstream
URL and exact revision/version, applicable license, local changes, and required
copyright/NOTICE text. Keep the required notices in the source and applicable
distribution notices. For generated code, record relevant source/tool provenance
and verify the redistribution terms; tool output alone is not proof of rights.
If origin or terms cannot be established, do not add the material until resolved
or replace it with an independently implemented equivalent. This is a prospective
review rule, not a claim that historical source is already cleared.

The generated `gradlew` and `gradlew.bat` scripts retain their upstream Gradle
Apache-2.0 headers. On wrapper upgrades, compare the scripts to the corresponding
upstream release, preserve the headers and review local modifications rather than
treating generated files as exempt from attribution.


## Owner decisions and AI routing

Owner decisions for provider keys and model routing:

- **AI provider keys:** every build ships without provider credentials. Users add
  their own keys on-device. Upgrade removes old build seeds and unmarked legacy
  values; explicitly user-entered keys survive. Never add a secret BuildConfig
  field, CI injection or build-time fallback.
- **Selected AI model (owner decision):** each mini-app has a model mapping.
  AI Model Settings defaults to “Use same model for all mini apps”; turning it off
  enables independent Nutrition, Spends and Period choices. Turning shared mode
  back on applies the currently displayed mini-app's model to all apps while keeping
  individual choices for later. Every feature task declares its owning mini-app;
  Nutrition photo capability checks use Nutrition's selection too. An online Spends
  choice permits relevant transaction text to reach that provider; a downloaded
  local Spends choice keeps inference on-device. There is no cross-provider fallback.
  Normal tasks ignore legacy per-task overrides. Durable jobs pin the selection when
  queued; explicit Retry captures that mini-app's current model and a fresh
  generation. Mappings and shared mode survive encrypted backup/import.

Other audit follow-ups that genuinely need external evidence or an owner decision
belong in the Notion project rather than being guessed (notably signing enrollment
and physical-device acceptance). Current source and installed identity are both
`com.mrperfectlyfine.petu`; follow the package-transfer procedure described in
[Data and backup](02-data-and-backup.md).


## Error handling

Fail fast on app errors. Never automatically retry failed network, AI, download,
backup, ingestion or sharing operations, including JSON-repair inference. Preserve
saved inputs and useful errors; only an explicit user Retry starts another attempt.
New work and resuming genuinely interrupted work may run automatically, but startup,
connectivity changes, periodic workers and import must not revive failed work.
Check/renew expired credentials before a later explicit attempt; never replay the
failed API request. Fail-fast workers must persist and surface failures with a
usable user retry path. Streaming and HTTP errors must give the same quota/auth
guidance, and one failed item must not block unrelated new work. Device-local failure
gates must survive process restart and clear only on explicit Retry; document deliberate
backup exclusions for network-specific state. Mutual People approval is a Period
setup wait: a fresh authenticated approval can continue only approval-marked Period
work, while genuine network/domain failures still require explicit Retry. Retain the last retry handle until a remote change succeeds; a failed synced-item deletion normally must not discard its local record. Nutrition meal deletion is the explicit exception: delete locally first, then attempt Google Health cleanup independently with at most three retries and a final failure toast.


## Product behavior

### Analysis Rules

Spends remembers corrections only after explicit user review. Its generated analysis
prompts must be visible and editable in **Analysis Rules**; never regenerate over a
saved user edit. Persist rules and their version history in Finance's database and
backup payload. Rule changes apply to future captures; existing spends retain the
exact applied prompt versions and manual corrections. The rule editor exposes the
message format and full prompt, defaults to all four analysis fields, and omits
scope/sender/source/field/priority/editable-example/test controls. A copyable,
read-only original message may accompany the current settings. New rules can be
drafted locally from retained captured messages or saved transaction originals;
selection must not track a spend, run AI or save/apply a rule. Back while typing clears
focus and dismisses the keyboard before leaving the editor. The editor fills the
screen and returns through Back; it cannot be dragged down or dismissed by tapping
outside. Its fields can scroll within the page. Show only the latest rule settings,
without version-history or restore controls; retain immutable history in storage
and backups.
Analysis status must
follow persisted results without overwriting unsaved edits or showing conflicting
progress/failure/review banners.

### Provider selection

The owner removed ChatGPT account sign-in from product UI (ADR-011).
Show ChatGPT for OpenAI API-key access, alongside Gemini, Claude and Local.
Do not offer account login/consent controls or automatically replace a persisted
account selection with API billing. Existing selections/pinned jobs and encrypted
legacy credentials remain separate; changing providers requires an explicit choice.
Deleting a selected local model also retains its selection until the user downloads
it again or chooses another model. Never promise Free-plan inference entitlement.

### Product copy and Spends range

Keep normal product UI focused on what a feature does, what the user needs to do,
and the visible consequence. Avoid exposing implementation details such as install
IDs, cryptographic keys/fingerprints, storage formats, queue mechanics, parser
internals, or similar jargon unless the user needs that detail for a concrete
decision or troubleshooting step. Technical detail belongs in engineering docs and
logs, not routine screen copy.

Spends home is intentionally **monthly-only in the visible UI for now**. Weekly
aggregation may remain dormant in the range logic, but do not re-add a Week/Month
control until the deferred roadmap follow-up is picked up.

## Contextual help

Use an accessible info icon beside the setting it explains when a control only
opens help text. Give the icon a meaningful accessibility label. Reserve text
buttons for actions such as saving, starting a transfer, or opening system settings.

## Editing and deleting list items

When a list supports both editing and removal, use `PetuEditDeleteActions`
at the trailing edge of each row. Spend categories and Analysis Rules are
examples. Keep the pencil first and the error-colored trash icon second.
Give each a separate 48dp touch target and an accessible label naming the item.
Keep these actions visible even when the row also opens details.

Open the editor with the current values. Preserve the draft on validation or
save errors and provide explicit save and cancel actions. Before removal,
identify the item, explain what will change and offer a destructive confirmation
and Cancel. Use “Remove” when hiding a choice and “Delete” when deleting a record.

## Shared controls and layout

Keep floating actions above scrollable content rather than placing them in an
opaque full-width action bar. Scaffold padding clears its bottom bar, not a floating
action button; reserve enough trailing list padding to scroll final Retry/Delete
controls above the button. Verify the final scroll extent on a narrow viewport.

Back navigation has no page transition, including predictive Back. Set both ordinary
and predictive pop transitions explicitly so Navigation defaults cannot shrink the
outgoing screen. Forward navigation keeps its existing transitions.

Primary clickable controls inside Petu mini-apps (filled/outlined pill CTAs,
date/action pills, and floating action buttons) use the current theme accent rather
than hardcoded dark/neutral styling. Use the shared `PetuPillButton` for primary
actions and `PetuOutlinedPillButton` for secondary actions instead of hand-styling
screen-local pills. Even the outlined variant carries a light theme-tinted background
(rather than a bare white button), so primary/secondary actions feel like one system.
Destructive/back/navigation controls keep their semantic or neutral treatment.

Reuse same-purpose controls across mini-apps and the shell; follow the component
matrix in `docs/super-app/03-shared-infra.md` §3. Use `PetuSelectField`/`PetuSelectMenu`
with field-width popups, `PetuEditableRow` for inline value editing and
`PetuActionButton` for slot-based actions. Never present Save/Cancel/Retry/Download
as bare clickable text: use a visible themed button or a labelled icon button with
at least a 48dp hit area. Ordinary selectable/navigation rows and calendar cells
remain rows/cells. The root shell owns and consumes system/bottom-bar insets;
embedded Scaffolds use zero content insets and editable pages apply residual IME
padding once. Dialog/sheet windows own their insets. Check large fonts, theme accents,
RTL, keyboard geometry and accessibility on a phone for visual changes. Button
padding/icons participate in width measurement. Keep the shared date picker's
edge arrows and compact month/year selectors on one row at narrow/large font
sizes; other grouped controls may wrap rather than clip.

Full-screen dialogs own a separate Android window. Match their status/navigation
bar icon appearance to Petu’s light surface even when the OS uses dark mode;
the parent Activity’s edge-to-edge settings do not automatically carry over.
Verify contrast in an actual screenshot.

For emulator interaction, scrolling and screenshot evidence, follow
[functional testing](FUNCTIONAL-TESTING.md).

## Local-model capabilities

Local capabilities describe the exact downloaded artifact and implemented runtime,
not the model family alone. Gemma 4 E2B supports text and image through LiteRT-LM's
native CPU vision path; other current local entries are text-only. Disable Nutrition
camera/gallery actions for a text-only selection, retaining text/voice/saved meals.
Validate capability again when queuing/executing; do not discard images or switch
providers on failure. Native phone inference remains a device acceptance check.
Vision requests may contain only images with instructions in the system prompt
(Nutrition's actual worker payload). Test that caller shape when adding capabilities;
do not invent a mandatory text part at the provider boundary.
## Notifications and backup entry

An OS permission does not grant a broader product data scope on upgrade. Version
notification-capture consent when expanding which apps are collected, check it
before posted and reconnect-snapshot ingestion, and migrate older backups without
implicitly granting the new scope. Existing records must never stand in for consent.
Optional introductions must allow access to records if saving completion fails.

Notifications use the shared alpha-only Petu small icon from `:core:common`, not
Android's generic sync/download/error icons. Import chooses the file first; its
password field applies only to encrypted files and accepts any non-empty password. Every import still
requires replacement confirmation.

## Analysis prompt composition

Every matching spend rule sends the base task instructions, exact saved editable
prompt and matching message format to AI, even when fixed directives are present.
Keep generated editable prompts brief (format introduction, Category/Direction and
relevant correction lines); never duplicate schema/unit boilerplate into them.
Compact only exact old app-generated boilerplate in an editor draft. Preserve custom
prose, original saved revisions and applied-spend snapshots until an explicit save.

## Dates and permissionless entry

All mini-app date selection uses the shared `PetuDatePickerDialog`. Keep its main
calendar surface white, title/accent interactions theme-colored, and month/year as
separate directly-scrollable selectors; do not fork mini-app-specific calendar
dialogs for normal date picking.

An open date picker retains its absolute selected date and browsed month through
rotation, process recreation and live limit changes. Limits must not reset an
unconfirmed draft. If tighter limits disallow the selected date, keep it visible
and disable OK until the user chooses an allowed date. Callers retain the initial
picker date when opening it instead of recomputing it from a changing current day.

Treat hardware/media permissions as capability-specific, not as gates for the whole
screen. When a feature has a meaningful permissionless path (text entry, system file
or gallery picker, saved data), keep that path usable and ask for the permission only
when the user chooses the capability that needs it.

Nutrition voice entry reuses Android's system speech-recognition activity and feeds
the transcript through the existing text nutrition-analysis task. Do not create a
parallel voice nutrition pipeline or add a Petu-owned `RECORD_AUDIO` permission
unless the owner explicitly decides to replace the system recognizer. Because the OS
speech provider may be cloud-backed, never label this path offline by default.

## Durable AI execution

Slow **AI analysis is durable background work**, not screen-owned work.
Nutrition analysis and Finance title/category enrichment persist a
pending row first, pin the exact selected model id plus an opaque job-generation id,
then run through foreground WorkManager. Every worker must re-read the row and match
that job id before applying a result; backup restore/retry creates a fresh generation
when needed so stale WorkManager executions cannot overwrite restored or newer data.
The unique WorkManager name includes the generation id for the same reason.
Import callbacks still own the exclusive restore lease: do not capture a new UI
command generation there. Pending-work recovery must wait for stable admission
from an independent scope and re-read the current job before enqueueing; otherwise
restore may fail or an early worker may exit without processing its pending row. Keep
local inference serialized inside `LocalLlmProvider` so separate feature workers do
not drive one LiteRT-LM engine concurrently.

Nutrition photos use the same durable queue with a vision-capable selected model;
local text-only models reject images. Favourite-meal logging bypasses AI. Finance
queues either the selected online model or a downloaded selected local model.
Pinned worker execution must still enforce task routing policies. Completion
notifications are contextual/best-effort: request
`POST_NOTIFICATIONS` when a user enables/queues the background feature, but the
durable job must still finish if notification permission is denied. Meal and transaction
analysis notifications use a generic public version when Android redacts sensitive
content. Keep record names, categories and totals in the private notification body.
Meal notification
taps read the current saved state: incomplete/failed meals open today's Daily
Nutrition; completed meals open nutrient details. Confirm before deleting a meal
whose analysis is queued/running/failed, then cancel its job and clear its notifications.
Already-running synchronous local inference must finish safely before releasing the
engine; cancelled results are discarded (see ADR-004).

Consume a notification deep link once on a fresh Activity launch, and consume every
new link delivered through `onNewIntent`. On Activity restoration, strip the original
link from the client Intent without replaying it: Android may restore that original
Intent after process death, while Navigation already owns the restored route and
unsaved draft. Verify cold and warm notification taps plus process recreation from
a notification-opened editor; a clean launcher-only check does not cover this case.


## Backup coverage is part of every persistence change

Any PR that adds or changes **durable user state** (Room entity/column/table,
DataStore preference, app-private user file, queue/outbox/receipt, or similar) must
update backup/export+import in the same PR. Do not leave this as a later cleanup.

For each durable change:
- update the owning `BackupContributor` payload/version/import defaults as needed;
- make automatic backup request a debounced `AutoBackupScheduler.requestBackup()`
  after the successful durable mutation (normally at the repository/persistence
  boundary so every caller is covered);
- add/extend a round-trip or restore regression test for the new state;
- document any deliberate exclusion. Device-bound secrets/credentials, backup
  password/folder permissions, downloaded local-model binaries, and caches are not
  backup payload data.
- after a successful import, automatic backup must represent the restored state too.

A feature is not complete merely because its Room migration is correct: its new
state must survive export -> app-data wipe/reinstall -> import.


## Shipped mini-app scope

Ship only Nutrition, Spends and Period. Todo, Notes and Net Worth/Investments were
removed completely, superseding the former keep-hidden-modules policy. Do not
restore their build edges, source, routes, listeners, workers or backup contributors
based on historical docs. Upgrade cleanup deletes only the known retired stores/sidecars
and consent files, preserves retained data and requests backup after deletion. Old identifiers may remain solely for upgrade cleanup and
old-backup compatibility tests; imports ignore unregistered domains. Verify all
remaining modules, rather than disabling any retained tests for CI savings.


## Runtime dependency compatibility

For native/runtime-heavy libraries such as LiteRT-LM, do not treat compile-green as
sufficient when bumping versions. Inspect the artifact's declared runtime
dependencies in the same PR and align any explicitly pinned Kotlin/coroutines/native
runtime versions. Keep a small regression test for any ABI that has previously
failed on-device; a `NoSuchMethodError`/linkage crash is a dependency-graph bug,
not a network/model-download failure.
