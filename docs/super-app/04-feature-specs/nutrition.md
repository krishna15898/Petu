# Feature Spec — Nutrition (`:feature:nutrition`)

Nutrition owns meals, saved meals, daily totals/targets and capture/edit flows.
Shared AI and Google Health adapters live in core; feature prompts and data stay here.

## Mini-app integration

- `manifest`: id `nutrition`, entry route `DailyAnalysisRoute` (daily totals and meals).
- `dashboardCard`: daily calories vs. target. Wide adds protein, carbs and fat.
  Expanded adds macro goals and available fiber and sugar totals.
- `settingsEntries`: contributes the feature-owned Daily Nutrition Targets and
  Favourite meals controls directly to main Settings.
  The same group is reused by `NutritionSettingsScreen`, reached via the gear
  icon on `DailyAnalysisScreen`. Integration controls remain dormant for future work.
- `backupContributor`: domain `nutrition` v7 — meals, **saved meals**, targets,
  profile prefs, plus meal images via `BackupWriteContext.putFile`.
- Nav graph: `capture → analysis ⇄ dailyLog`, `savedMeals`, `textInput`, targets
  screens — converted to `@Serializable` routes; the URL-encoded-JSON argument
  passing (`savedMealJson`, `textResult`) becomes typed route args / shared
  ViewModel state.

## AI and retained Google Health implementation

Google Health/Fitbit sync is deferred for the first public release.
Keep its implementation and engineering notes for future development, but omit all
feature mentions from public policy/support pages, About, walkthroughs, listing copy
and screenshots. This includes notices saying the integration is unavailable and
historical brand references in the founder story. Remove unused branded screenshot
assets; never replace real app illustrations with generated mock UI.
`GoogleHealthConfig.ENABLED` is false: settings, badges, status/retry/review UI and
authorization entry points are hidden/inactive. Production DI selects an inert
repository lazily, so it does not initialize credentials or Google HTTP access.
Meal saves/AI completion admit no new sync attempt. Old deletion workers exit
without requests or consuming durable outbox records; no cleanup recovery/toast
observer starts. Existing meal references, bindings and archives remain compatible.
The integration contracts below describe retained code for future re-enablement,
which also requires renewed consent, public Google review and migration acceptance.

Meal analysis, AI edits and target calculation use Nutrition’s model selection
and pin it in their background queue. ChatGPT in
settings uses API keys; account sign-in was removed from UI (ADR-011). Existing or
restored account selections require an explicit change, never automatic API billing.
All errors fail immediately and retain saved input/error for user Retry. Daily Nutrition
renders the saved specific failure on the meal row beside its Retry icon; AI edits
and target calculation use the same safe provider guidance.
Local execution failures include their stage and safe SDK status for phone
diagnostics; raw native messages and user input are never part of that guidance.
Existing meals/profile input and current targets survive failed attempts. Import
preserves failed state while assigning fresh generations; only pending/interrupted
jobs resume automatically. Photo input requires a model with implemented image support.
An explicit AI edit sends the current meal draft and the user's correction. It also
includes the original description or voice transcript and the favourite's name and
nutrient details when those were the meal's source. A pinned model with image support
also receives the meal photo when available. The current draft reflects earlier edits,
and the newest correction controls portions. Previously completed meals use the
source details already available on their record.
Google Health failures keep local meal changes and a durable per-meal retry handle.
The connection uses native Google authorization, verified Health account identity
and account-bound resource names (see [shared integration](../03-shared-infra.md)).
Initial connection and explicit reconnection first show a dedicated data-use
disclosure. It explains nutrition read access for account binding, meal name/time/
nutrient uploads, write/delete access and disconnect limits. Only Continue to Google
launches authorization; Not now or dismissal leaves local tracking available. The
open disclosure survives configuration recreation and never starts authorization
merely because it was restored.
Legacy Fitbit numeric IDs remain preserved until explicit user review/removal of
the previous remote copy. They are never converted to Google resource names.
Daily Nutrition shows only a small sync badge beside the meal time while an account
is linked: red until the current meal is synced, teal after success, and
hidden when unlinked. A remote ID alone is not success if a newer edit or sync is
pending/failed. Connection changes update the badges live. Cards contain no Google Health
error paragraph or retry button; nutrient details retain the saved error and explicit
Google Health-only Retry. Automatic sync failures produce no failure toast and do not turn
successful meal analysis/save feedback into an error. AI completion still reports
the successful analysis. Its completion fence ignores remote-sync bookkeeping
(resource links, error/attempt, unconfirmed-write marker and operation name), while
still rejecting genuine meal or analysis changes. Retry never reruns AI.
Full meal edits replace the Google Health entry: Google does not support modifying anonymous
nutrition logs after creation. Delete the saved remote ID once; only after
success (or 404) clear that matching ID durably, then create the current saved meal
and attach its returned ID. A failed deletion retains the old ID; a failed creation
retains no ID, so explicit Retry creates without repeating a confirmed deletion.
Cancellation shields confirmed side effects, concurrent edits preserve the current
link, and superseded/deleted/restored rows cannot receive a stale replacement.
Sync admission rejects duplicate attempts atomically, including taps that read the
first pending write before UI collection. Newer saved edits commit their own retry
handle before waiting for that meal's active request. Before sending, recheck the
saved attempt and use any remote ID returned by the preceding creation; superseded
queued snapshots send nothing. Cancellation retains the newer retry handle. A new
edit is new work; failed work still requires explicit Retry. Manual saves (including
favourite quick logging) and AI completion commit the sync retry handle with new
nutrients before external sync. Local success still navigates to Daily Nutrition.
Manual Save/Update admits one operation at a time while its local write and Google Health
request finish; repeated taps cannot create another meal or repeat the update.
Google Health receives the original RFC 3339 instant and local UTC offset, independent
of the display locale. Fractions and nutrient units are preserved/conformed to API units.
Startup and import never retry failed sync automatically;
import gives retry handles fresh identities. Older responses cannot clear or replace
a newer attempt, restored state or a changed food payload. Expiry is checked
before a later user attempt, without replaying a failed API request. Confirmed meal deletion from both Daily Nutrition and nutrient details removes the local
row first and cancels its analysis/notifications without waiting for Google Health. A linked
Google Health cleanup intent is committed atomically with local removal in a device-local
outbox. Startup recovers unscheduled intents into independent unique WorkManager
work; enqueue failure cannot lose the log ID. Attempts are persisted before sending,
and retired intents prevent late work from sending again. There is one initial
attempt plus at most three retries, with linear 10-second backoff and a 30-second
limit per attempt. Success (including an already-absent log) is silent; final failure
persists a delivery receipt before retiring the cleanup intent. The foreground
consumer shows “Couldn't delete this meal from Google Health.” and then acknowledges it;
a headless process stop cannot lose the warning. Receipt write failure retains the
cleanup handle without sending a fifth request. Abrupt death after showing but before
acknowledgement may repeat the toast. This never restores the local meal. Leaving the screen does not cancel cleanup. This is
the owner-authorized exception to automatic retry restrictions; AI and other Google Health
operations retain fail-fast behavior.
An already-started Google Health creation request completes inside a cancellation-shielded
section with a configured 60-second HTTP request timeout and a separate
30-second native authorization bound. Rejected-token cache invalidation is bounded
to 10 seconds and never replays the failed API request. Its returned ID
is atomically attached to the current meal, preserving concurrent fields, or queued
for deletion if the meal disappeared or already has another ID. A stale restore
generation queues cleanup instead of attaching to an imported/reused row. Ordinary
edits preserve newer attached IDs instead of clearing them from stale snapshots.
Local deletion never waits for this section; it also cannot resurrect the meal or discard
a delivered ID when the analysis job is cancelled. No creation retry is introduced.
If the server commits but the connection/process dies before delivering any ID,
the remote outcome is unknown; the app never guesses IDs or deletes by meal text.
Before creation, persist a write marker independently of ordinary edits. A pending
operation, uncertain server result or process stop keeps this marker and any returned
operation name. Retry first requires the user to check/remove a possible remote copy
and explicitly authorize a new upload. Legacy Fitbit links use the same review gate.
Create admission also commits the actual upload name/time/account to a device-only
journal. If the local meal is deleted or replaced by restore before an uncertain
result, Settings retains an unconfirmed-upload reminder for explicit food-log
review. A confirmed result instead attaches or queues cleanup and retires the
journal entry. No journal entry is automatically uploaded again.
A pending deletion retains its existing resource and can be explicitly retried
idempotently. Same-install cleanup receipt storage keeps its historical namespace;
old WorkManager class names resolve to a compatibility worker that never calls the
retired endpoint. Legacy numeric cleanup handles remain preserved in their old table.

Four `LlmTask`s (see `03-shared-infra.md` §1 table), prompts centralized in
`NutritionPrompts`. Typed task invariants:

- **`compute_targets` returns its own typed schema** instead of smuggling a JSON
  string through `ParsedNutritionResponse.foodName`.
- Target calculation persists a Room job with the profile, selected model and a
  snapshot of current goals, then returns to Nutrition Targets. Foreground
  WorkManager owns execution across navigation/process recreation. Notification
  permission controls alerts only. Failed calculations keep existing goals and
  require explicit Retry, which captures the current selected model and a fresh job
  identity; changing goals while a job runs rejects its late result.
  Active jobs survive encrypted backup/import with fresh identities; rescheduling
  waits until restore/rollback completes. Stale workers
  cannot change restored targets. The form explains reference-only AI estimates and
  recommends a doctor for personalised goals.
- Target generation accepts valid partial results: returned goals update the current
  saved goals, while every omitted custom goal stays unchanged. Unset goals keep the
  app defaults. Empty, unknown, duplicate, nonfinite or negative target results are
  rejected as a whole, preserving all current goals and offering manual editing.
- Nutrient standardization against `Nutrients.allNutrients` stays, as a pure
  function in the nutrition domain layer.
- Online providers switch to native structured output (schema-enforced JSON) —
  schema-constrained JSON where supported.

## Layout and daily totals

Text-only meal capture uses the shared Back/title header at the top of the page,
without reserving camera-control space above its heading.

Manual nutrient editing scrolls the whole page so the keyboard cannot compress
the nutrient list beneath the photo and title. Read mode keeps its inner nutrient
list at ordinary portrait sizes; landscape and large text use page scrolling.

- The dashboard and Daily Nutrition share default goals: 2000 kcal, 300 g carbs,
  50 g protein and 70 g fat. Manual target saving validates the entire draft before
  replacing custom goals; malformed numbers never produce a partial save. Leaving
  a target blank removes its custom goal, so daily totals return to the app default.
  Other nutrients remain unset until a custom goal is entered. Cleared targets stay
  cleared through backup and restore. Unsaved target drafts survive activity/process
  recreation; landscape and very large text use page scrolling so all fields remain
  reachable.
- Date shortcuts wrap as whole buttons on narrow screens and at larger font sizes.
- In favourite-meal selection mode, both system Back and the top-bar Back clear
  selection while keeping the favourite list open; another Back leaves the screen.
  Single-delete confirmation names the chosen favourite; bulk confirmation states
  the selected count.

- Add meal floats above the meal list without a full-width blank action strip.
  Trailing list padding lets the final meal and Retry/Delete controls scroll above
  the button; do not count shell/system insets twice.

- Nutrient detail/read and manual-edit modes use the same row geometry and number
  formatting; editing only adds a subtle inline highlight.
- The food title is centered and the nutrient list expands into the available
  vertical space, scrolling only when necessary rather than leaving a dead area.
- Daily-target overflow keeps each nutrient's semantic color: the normal target
  bar remains in that color and a darker secondary bar visualizes the amount over
  target.
- A saved calorie target of zero remains zero. Home and Daily Nutrition show an
  empty calorie bar for zero intake and a full bar for any positive intake,
  including fractional calories; they do not divide by zero.
- Text-created meals render as text-only cards. A missing/nonexistent image file
  never reserves an empty 72dp thumbnail slot.
- Meal-card macro summaries wrap complete icon/value groups on narrow layouts or
  larger text, keeping each amount and unit on one line.


## Voice meal entry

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

## Durable meal analysis

AI meal capture no longer blocks on the selected provider. Typed descriptions,
system-speech transcripts, camera photos, and gallery photos all persist a pending
`LoggedMeal` first and return to Daily Nutrition immediately:

- the exact selected model id and an opaque job-generation id are pinned on the meal;
- Text and voice capture retain the original description while pending. Camera and
  gallery capture save a private copy for background analysis. The app deletes the
  temporary CameraX file after decoding or on capture or admission failure.
  On startup it removes abandoned camera and encoder files from previous processes.
  Only successfully encoded, nonempty JPEGs move into the private image store.
  An empty private marker records each handoff until the next process startup.
  Recovery checks logged meals and saved meals before removing an unclaimed
  image. A blocked restore or unreadable database defers cleanup. Gallery
  originals stay in the user's library. Previously saved photo descriptions remain
  available to their existing analysis and edit flows.
- Daily Nutrition renders Waiting/Analyzing state immediately and excludes empty
  nutrients from totals until the same row is updated;
- foreground WorkManager executes the pinned model, whether it is local or online,
  normalizes the result, updates the existing row, syncs Google Health, and posts completion
  macros when notifications are allowed;
- deleting a pending/running/failed meal requires confirmation; deletion cancels
  its unique work and immediately clears that meal’s ongoing/result notifications.
  Foreground admission and terminal notifications recheck the row inside the same
  stable state lease as deletion, so a late job cannot resurrect the meal or post
  an obsolete result. Already-running synchronous local inference may finish in
  the background; late results/errors are discarded. Pinned SDK cancellation and
  upstream teardown concerns are owned by [ADR-004](../adr/ADR-004-local-inference-litertlm.md);
- failed jobs remain visible with an aligned, themed Retry button and refresh icon,
  which creates a new generation. Analysis failures show actionable messages. Unexpected
  capture, meal-loading and target errors reach diagnostics without exposing exception
  messages in the UI.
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

AI meal edits use the same durable worker: save the instruction, draft nutrition,
selected model and fresh generation, then return immediately to Daily Nutrition.
The existing row shows **Editing meal…** and retains its prior nutrients, photo,
date and Google Health link until success. A failed edit keeps its instruction for explicit
Retry; deletion/import fences also reject late edit results. Nutrition backup v3
carries pending edit instructions; older archives default to ordinary analysis.
The Today, Yesterday and Past date shortcuts spread across the available row.

## Meal photo orientation

Camera capture follows physical phone orientation while resumed, even when display
rotation is locked. Stop the orientation listener on pause/disposal or when camera
permission/vision capability is unavailable. Gallery and camera imports share
Android ImageDecoder, which applies EXIF rotation/mirroring before saving bounded,
software-decoded pixels; stored JPEGs must not apply that orientation again.

Nutrients fits the whole photo without stretching or cropping. Rotate photo turns
an older incorrectly oriented image clockwise. A logged meal saves a new uniquely
named image and atomically replaces only its expected image reference; nutrients,
dates and Google Health links remain unchanged. A photo-only change does not invalidate an
already queued food sync, since the image is not part of Google Health's food payload;
the rotate action itself starts no AI or remote sync. Keep the original file and request normal
automatic backup after a successful reference change. Existing nutrition backups
already carry the referenced image, so no payload/schema migration is needed.
For a favourite/new-meal draft, the corrected image is carried into Save meal or
Save favourite without changing the original preset.

## Capture and local-AI quality

- AI-only wire responses use a complete numeric object: `nutrients` for meals and
  edits, `targets` for daily targets. Keys are stable ASCII versions of canonical
  names (`VitaminA`, `FolateVitaminB9`); the task serializer restores display names
  and canonical units. Missing/extra keys, strings in place of numbers, nonfinite
  or negative amounts fail before any saved state changes. Persisted DTOs, backups,
  manual editing and shared records retain the canonical nutrient list. The compact
  shape avoids the pinned decoder's literal-space bug and makes room for output on
  small-context bundles. All four tasks bound output at 1024 tokens.
- Camera hardware and permission are optional for meal logging. A device without
  a camera is never asked for camera access. Capture uses the device's default
  rear camera at its default zoom, with the default front camera as a fallback.
  It requests 4:3 preview and capture and places the full, uncropped preview
  below a black header for Back and Flash. The preview frame follows the screen
  orientation and reaches both sides when it fits at full width. The capture
  actions sit together with 8 dp of space above the navigation bar.
  The Home, Nutrition, and Settings bar stays visible below the camera.
  CameraX can use a supported ratio when 4:3 is unavailable.
  Initialization/binding failure shows camera-unavailable guidance and disables
  the shutter without retrying in a loop.
  Gallery, favourites, text and voice remain available independently. With a vision-capable model,
  Capture keeps the camera layout when permission is absent: the preview area shows
  an explicit camera-access action and message, the shutter is disabled, and the
  gallery, favourite meals, text and voice shortcuts stay available below it.
  Permission is requested only from that action; a permanent denial offers app
  settings instead. Returning from settings refreshes the permission state. The
  system gallery picker does not require camera access. A text-only model keeps the
  description form and disables photo actions. These paths retain the selected day.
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
- Saved meal details keep **Edit with AI** and **Edit** in the footer so the
  nutrient list has more room. Manual editing or an unsaved AI/date/nutrient change
  replaces the AI action with **Save changes**. **Done** leaves manual mode without
  saving; a changed draft keeps Save available. Change date is in the edit area.
  New meals retain their explicit **Save meal** and date actions. Failed meal and
  transaction analyses use an accessible 48dp Retry icon, with no visible button text.

AI target profile controls wait for the first persisted preference read before
allowing edits or calculation. A failed initial read keeps the saved profile
unchanged, shows useful guidance, and requires an explicit Retry; the app never
retries that failed read automatically.

Unsent typed meal descriptions survive activity and process recreation in both
the inline capture form and the separate text-input screen.

Adding a new text, voice or photo meal from Daily Nutrition defaults to its selected
calendar day, including a past day. That absolute day survives capture/text-input
navigation and recreation; the submission supplies the current local time of day.
Queued captures return to the existing Daily entry and its selected day.
Capture entries without a selected day keep the current-date default. Explicit
timestamps and manual meal-date changes retain their existing behavior.

The global Home Nutrition summary follows the current local day and timezone,
including midnight while its entry remains open. Daily Nutrition refreshes its
Today/Yesterday labels, calendar bounds and local meal-date mapping from the same
day snapshot while retaining the selected absolute date. The selected date restores
with its Daily screen entry after process recreation; a new entry starts on the
current day. Day queries include the
local start and exclude the next local start, including daylight-saving changes;
they do not change saved meals or targets.

Manual targets keep unsaved edits when returning from AI target setting. Background results update saved goals; clean draft fields follow those updates while unsaved manual edits and validation errors remain. Reloading a logged meal after process recreation retains its unsaved manual nutrient draft, original comparison source and picked date. The date draft belongs to that meal-detail entry; opening another meal or favourite does not inherit it. Picking a date preserves the logged meal's time of day and changes no saved record until explicit **Save changes**. A new successful explicit AI edit replaces the draft once; loading or failed AI requests do not.

Nutrition mutations participate in the shared backup state gate. Commands capture the restore generation at the UI event, and durable commits reject stale commands after import or incomplete recovery. Provider and Google Health calls run outside short stable state leases; failed or stale commits keep local drafts and show actionable feedback.
