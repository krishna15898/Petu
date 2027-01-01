# Local functional testing

## Scope

Before pushing app changes, run the current APK in a local Android emulator and
exercise the affected flow. Run the whole-app smoke matrix for dependency/runtime,
shared UI, persistence or navigation changes, and when requested by the owner.
Documentation/tooling-only changes without app impact are exempt. This remains
local; it must not add every-push Actions jobs. Use [TESTING](../../TESTING.md) for
automated checks and [cloud setup](CLOUD-UI-TESTING.md) for constrained environments.

## Prepare

Use an isolated test installation and synthetic records, never personal data or
production credentials. Record APK commit/hash, API/ABI, screen size/density, theme,
font scale and network/provider configuration. Build the final source, including
any fixes found during testing; an older APK does not verify a newer change.

```bash
./gradlew :app:assembleDebug
adb devices
adb shell getprop sys.boot_completed
adb install -r -t app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n com.mrperfectlyfine.petu/com.mrperfectlyfine.petu.MainActivity
```

Select the intended device with `adb -s <serial>` if several are connected. Preserve
test data across before/after installs to check upgrade behavior. Backup replacement
and data clearing belong only on this isolated installation. Keep secrets out of
screenshots, XML hierarchy, logs and committed evidence.

## Observe, act, verify

Inspect the actual screen before tapping; derive coordinates from the current UI
hierarchy rather than reusing another device's coordinates. ADB supports this loop
without Appium or a browser:

```bash
adb shell uiautomator dump /sdcard/current.xml
adb exec-out cat /sdcard/current.xml > current.xml
adb shell input tap X Y
adb shell input text 'Synthetic%stext'
adb shell input keyevent 4
adb shell input swipe X1 Y1 X2 Y2 400
adb exec-out screencap -p > screen.png
adb logcat -d -t 500 AndroidRuntime:E '*:S'
```

Use fresh capture names and check command completion/files before inspecting them.
Wait for visible state changes, not an arbitrary long sleep. Cold software-emulator
launch is slow; inspect current activity and logs before diagnosing a timeout as a
crash. Open the PNG and verify alignment and content, not just hierarchy text.

Scroll the whole page/sheet and inner scroll regions before judging missing content.
Below-the-fold content is ordinary scrolling, not clipping. Verify keyboard focus,
Back dismissing the IME, cancel without writes, save followed by reopening, and
navigation back to the intended page. Test each distinct behavior once, at its owner.

## Whole-app smoke matrix

| Area | Minimum functional checks |
| --- | --- |
| Home / shell | Launch; check the purple Petu mark beside the Home title; open each shipped mini-app; Home/feature/Settings navigation and Back; retained records survive an APK update and app restart. |
| Spend categories | Add a category and use it on a spend. Edit it with the pencil, reject a duplicate, then save a new name. Check the picker and reopen the original spend to verify its saved label. Cancel removal, then confirm and verify the picker omits the new label until added again. |
| Spends | Add a synthetic spend; amount/title focus, selection and keyboard; save/reopen; recent date; all-transactions search and category/account filters independently and together; clear filters; check rounded card edges while swiping left on Recent transactions and History, then release to open deletion. Cancel on one surface and confirm on the other. For a synthetic notification spend, verify the original remains in Captured notifications marked Not tracked and can be tracked again. |
| Shared expenses | Edit a saved split: add a saved person outside the original group, uncheck/reselect either person, save/reopen and restart; allow explicit 0% and zero amounts for sender or peer; auto-fill the last selected share, including zero; reject no participants and totals above/below the original. Check keyboard, Cancel and 130% text; show current positive shares without history, and hide a collapsed split. Open Pending sync from its transaction-count button; verify grouped/clickable entries and exclusion of zero shares while clearing work stays durable. Verify removal revisions clear a previously received share, survive backup and cannot be undone by an old replay. Verify real delivery on two updated devices using the sharing checks below. |
| Analysis Rules | Search the list by rule name and message format. Create a rule from both a captured spend and a manual spend. Cancel one draft, save the other, and verify the existing spends stay intact. Use the pencil to view or edit the format and prompt, and use the bin to confirm deletion. Verify saving a previously inactive rule applies it to future matches. Back while typing stays in the editor and then returns to rules; no swipe dismissal or version controls; reopen saved changes. Create an account inline in the transaction editor, review the account correction, save the rule and reopen the mapping; verify the database upgrade and backup roundtrip. Matching AI behavior needs an available provider. |
| Nutrition | Today/Yesterday/past-date selection; meal entry and cancellation; saved meal/nutrient editing and totals when fixtures exist; incomplete/failed analysis shows explicit icon Retry and deletion confirmation. |
| Period | Log/reopen/edit a period; month paging and day actions; symptom draft Cancel/Save/history; shared date selectors; scroll calendar/legend. |
| Settings | Feature settings destinations; theme controls; provider/model choices and capabilities; local Download/Delete/Cancel controls; photo gate for text-only selection; backup password gate and export/import on isolated fixture data. |

Calendar header checks: previous arrow, month selector, year selector and next arrow remain on the same row at normal/130% text on a narrow viewport. Selectors and navigation keep their date limits and restored draft. Monthly-total taps show every nonzero category, including entries beyond the five home bars.

For UI changes inspect normal and 130% font scale on a narrow viewport. Check full
scroll extent and affected dialogs/menus/keyboard, including shared date selection.
Use `adb shell settings put system font_scale 1.3`, then restore `1.0`. Do not add
redundant checks of the same shared control on every screen unless its wrapper differs.

## Two-device sharing acceptance

Run the [local pair](CLOUD-UI-TESTING.md#two-device-emulator-setup) first.
For each isolated route confirm both saved peers, go to Petu Home on both
and run `./lab idle-home` to capture before and after 90 guest seconds.
Without refreshing People, send and edit a split, then invite, accept and
toggle synthetic Period history on, off and on again. Verify the receiving
screen and totals after every action. Repeat in reverse on a fresh pair.
Record first-attempt failures separately from manual Retry. A TCP echo or
an outbox entry alone cannot prove delivery. Check two same-name devices
stay distinguishable and that settlement photos match their respective IDs.
Verify enabling Nearby sharing takes one tap. Open each Connections switch
with its radio off and verify it opens the appropriate Android control when
Petu cannot enable it. Verify Nearby sharing and Connections appear in one card.
Open the info icons beside Nearby sharing and Wi-Fi and check the pairing and
same-network guidance. Verify Wi-Fi sharing works without a location prompt.

For NFC, use two NFC-capable physical phones on the same Petu edition. The
receiver needs host card emulation. The emulator lab checks Wi-Fi and Bluetooth.
Use the NFC transport tests for APDU framing and authenticated delivery if a
physical tap is unavailable. Record actual phone-to-phone verification separately.

1. Turn Wi-Fi and Bluetooth off, leave NFC enabled, and open **People & sharing →
   Connections → Share by NFC** on both phones. Verify the receiver starts
   listening automatically. Select **Send by tap** on the other phone, then
   hold the backs together until the sender shows a result.
2. Check that both appear under **Online nearby**. Attempt a tap before both save
   each other and verify no domain data arrives. Save each phone on the other.
3. Queue a synthetic split and a Period invitation, then tap. Verify the split
   and invitation on the receiver. Accept the invitation and switch roles to
   deliver the acceptance. If the invitation receipt was lost, verify the
   acceptance clears its retry state. Verify consented history and a subsequent removal.
4. Interrupt a transfer by separating or locking the phones. Verify that a
   transport error stays paused until explicit Retry in the owning mini app.
   Tap again and verify the receiver applies each transfer only once.
5. Edit a saved nickname, then remove the person and confirm the warning.
   Verify the existing settlement and re-pair the same device. Send another
   split and check that both shares appear under one settlement.

Use two phones running the same Petu edition and synthetic records. On both,
enable Nearby sharing and allow Bluetooth access. On Android 10 or 11 enable
Location and keep Petu visible.

1. Turn Wi-Fi off on both phones and leave mobile data off. Find each phone in
   People & sharing, save each once and confirm Bluetooth appears as their route.
   Send and update a split. Send a Period invitation and verify that the receiving
   partner still needs to accept it and that history only arrives after consent.
2. Join the same Wi-Fi while leaving Bluetooth enabled. Verify that each person
   has one row with both connections. For a successful send check the selected
   route in an instrumented run, or verify selection with the local transport
   test while verifying continued data delivery on the phones.
3. Interrupt a transfer already in progress by disabling its active radio or
   leaving range. Verify a genuine failure stays visible after the second route
   appears and after discovery refresh. If disconnection happened before the
   attempt, check that the share remains queued.
4. Leave only the other route available and tap Retry in the failed mini app.
   Verify delivery once, including a lost-acknowledgement case when possible.
   Check that a split revision or partner record was applied once and that other
   failed work did not resume.
5. Pause via the notification. Verify both radios stop publishing Petu’s profile
   and queued data survives. Resume sharing and confirm that the saved people and
   domain consent still apply. For older-version compatibility, pair an updated
   phone with a Wi-Fi-only Petu installation and exchange a supported split.

## Model timings, notification sources and About

Measure at least ten real runs per offered local model across nutrition text,
spend rules, targets and AI edits, plus Gemma photos. Keep exact source/task/schema
hashes, SDK/backend/thread/cache settings, each sample and outcome. Report task
means and sample counts descriptively; small repeated synthetic samples do not
establish statistical significance, phone speed or model accuracy. Keep these
reference values separate from installed-device observations. No paid online
benchmarks are authorized; HTTP adapter tests use MockEngine, and online device
measurements come from normal user requests.

For repeatable local reference timings, compile production classes as described
below, then run in the pinned Python environment:

```bash
python scripts/local-model-functional/benchmark.py \
  --work-dir /path/to/new-timing-cohort \
  --weights-dir /path/to/scratch/weights --photo /path/to/scratch/photo.png
```

The output directory must be new and outside Git. Existing weights are reverified
against the exported production catalog; missing weights are downloaded. Three
repeats of each of four text tasks give twelve runs per model, with three extra
Gemma photos. Each request uses a fresh engine, four CPU threads and a per-model
shared packed-weight cache. Only newly owned temporary caches are removed. An
optional `--cache-root` is preserved. Keep raw synthetic results/logs private;
publish only safe aggregate outcomes, means/counts, source hashes and checksums.

In the emulator, check an ordinary non-finance notification appears with a readable
app name while it creates no spend/AI job; a recognised finance source defaults on.
Use at least two synthetic app packages with notifications posted through Android,
including plain/expanded text. Confirm each expected ID/body in Android's
notification manager: an activity brought to the front may not have posted a new
notification. Include cold process start and listener reconnect.
For notifications without text extras, distinct IDs and a reused ID at a new posting
time must remain separate; reconnecting the same events must not duplicate history.
The history body remains the unavailable-text explanation, with no internal IDs.
Verify multi-app/status/search/month filtering, side-by-side fields, scroll-away
controls and progressive upward re-entry deep in the list. Check Edit with AI
returns to Daily Nutrition immediately with an Editing meal row, preserved original
values after failure and explicit Retry, and no stale result after deletion/import.
Verify the recent mini-app dock on Home/Settings and after restart. Verify
Tracked apps checkbox persistence, Add app search/multi-selection/Cancel/Save,
new-notification behavior after enabling/disabling, existing history not replayed,
listener reconnect and own-app feedback-loop exclusion. Verify backup round-trip
of choices and the older-archive defaults. Do not claim live Google Pay acceptance
from a synthetic notification fixture.

Verify Spends has no budget controls or summary. Import an older archive with a
saved monthly limit and confirm it stays hidden and remains export-compatible.

Open a pending shared-expense sync row and confirm it opens the matching original
transaction, including one from an older month. Verify Retry remains separate.
In AI Provider Keys, open the info action, scroll every help section at normal and
130% fonts, and inspect provider/data-sharing link destinations. Dismiss without
changing keys or enabling any account data sharing.

Check AI Models before history exists, after normal request completion/failure,
and after process restart. Inspect the last-ten overall/task windows, failure counts,
online/local choices and scrollable run-times dialog at normal and 130% fonts.
The model dropdown shows names only; the selected-model field has no timing summary.
There is no Previous downloads section. Retired model files cannot enable selection,
downloads or inference; an old saved choice asks for an explicit replacement.
Unmeasured model entries show no timing or timing action. After one device sample,
only its model entry/dialog shows the device history; no CPU references appear.
An emulator guard failure tests instrumentation, not native inference.

In AI Models, turn off “Use same model for all mini apps” and choose an online
Nutrition model and downloaded local Spends model. Change the Mini app dropdown,
navigate away/back, and check each saved provider/model plus Nutrition's photo
availability. Queue work in both apps, then change selections: pending work keeps
its pinned model, while explicit Retry uses its app's current choice. Missing local
weights must not route Spends online. Turn shared mode on from Spends, select a
shared model, then turn it off and confirm individual choices remain. Round-trip
an encrypted backup; older shell backups restore one shared choice and clear newer
mappings. Period may save a choice but has no AI action. Use synthetic providers
for automatic checks; live online requests need the owner's normal-use authorization.
About us and feedback must be reachable from Settings, remain readable at large
fonts, and open an addressed email draft with version only and no attachments.
Never send the draft during verification.

## Photo orientation and first-run walkthrough

On a phone with multiple rear cameras, open Nutrition capture with a
text-and-image model and frame a nearby plate. Check that the full 4:3 preview
starts below the black header and reaches both screen edges when the frame fits.
Check the live preview fits the available space after rotating to landscape.
Verify the shutter clears the navigation bar, all five capture actions remain
reachable on a shorter screen, the saved photo keeps the framing, and the rear
camera uses default zoom.

Capture a labelled asymmetric scene in portrait and both landscape directions,
including with Android display rotation locked. Confirm the saved detail image and
thumbnail are upright, not cropped or stretched. Import EXIF-rotated/mirrored JPEGs
and an already-normal landscape image; save/reopen without a second rotation. On an
older sideways saved meal, Rotate photo must preserve nutrients/date/Fitbit ID,
keep the original file, survive restart and travel with its chosen backup. Check
controls at normal and 130% fonts without losing nutrient/footer access.

For captured notifications, combine App and Status (All/Tracked/Not tracked) with
month and search, clear the filters, page months and recreate the screen. The
filter values must stay readable at 130%: App and Status stay side by side while
the card's two tracking actions remain in one row. Tracked
means linked to a saved transaction; ignored, failed and deleted links are Not
tracked. Check newest-first ordering across apps, including equal timestamps.
Two packages with the same readable label remain distinct. On an ignored-app message, check individual tracking separately
from app enabling. Keep “Track app” and “Track transaction” in one spaced row at
normal and 130% fonts on a narrow phone, with readable labels and 48dp tap targets.
Enabling the app must persist in Tracked apps and disappear from
old cards without converting them; only a new notification follows automatic
tracking. Exercise preference-write failure and explicit retry without replay.

On an isolated installation with no walkthrough flag, check all seven pages,
Back/Next/Skip/Finish walkthrough, large fonts and scroll extent. Completion survives
restart. Reopen App walkthrough from Settings and Close/Done back to Settings.
Verify the real screenshot excerpts and their navigation captions on each page;
the last page locates feedback without opening or sending an email. About us must
be the final Settings group after all mini-app settings, including at 130% fonts.
Check system-bar icon contrast on the light first-run modal, including with OS
dark mode. Rotation/process recreation retains the current page and scroll position; a notification deep link
received during the introduction opens its saved destination after completion.
Simulate a completion-preference write failure: show feedback and permit entry
without falsely persisting completion; the next launch may show the walkthrough.
For notification upgrades, seed legacy consent with Android access already enabled;
verify posted and active-snapshot bodies are not persisted. Review the expanded
disclosure in Spends settings; Not now keeps capture paused, Allow saves current
scope before opening OS settings. Restoring an older archive cannot expand consent.
On the first-run privacy page, explicitly choose Download and use. Check that the
download continues when advancing and that AI Model Settings shows the chosen
local model. Try a meal after download completion without API keys. Check the
queued, incomplete and failed-download guidance. After the last page, check
saving a name with and without a photo and skipping with Not now. Both paths lead
to the automatic Spends tracking prompt. Check that Open Spends settings leads to
Notification access and Tracked apps, and that access requires the explicit
disclosure and Android permission. Verify Not now leaves consent and permission
untouched. Settings replay offers the guide without first-run setup prompts.

## Integrations and failures

Exercise live AI, model downloads, notifications, Fitbit or nearby sharing only with
the required network, permitted credentials and supported device(s). Report blocked
checks by name and requirement. No offline fixture callback proves a real provider
request or downloaded native model. Native inference requires a supported runtime;
an emulator's capability label alone is not a successful image-analysis test.

For Nutrition deletion, test the atomic outbox with a real Room commit/reopen before
scheduling, a rejected enqueue followed by startup recovery, transaction rollback
on a failed local delete, and a durable four-attempt limit across new work requests.
Also hold a mocked upload response, delete the local meal, cancel its caller, then
return a synthetic remote ID: the row stays absent and cleanup is durably queued.
Test a concurrent edit/second upload and stale restore generation; returned IDs
must preserve current fields and never attach to an imported/reused row.
Verify the v6-to-v7 additive migration preserves existing rows and does not populate
cleanup from imported meals. Then confirm both a completed linked meal in nutrient details and
an incomplete meal in Daily Nutrition. The local row/totals disappear and details
navigate back before a delayed Fitbit response. Cancel leaves the row unchanged.
Navigate away/restart while cleanup is pending; it must remain independent. Verify
initial failure followed by success, three exhausted retries with one final toast,
an absent remote log, and disconnected Fitbit without restoring the meal. Exhaust
cleanup while no Activity exists, stop the process after its worker completes,
and reopen: the durable failure toast must appear and be acknowledged without
resending cleanup. Kill before acknowledgement to verify at-least-once delivery. Use
controlled repository responses for retry timing; real Fitbit requires an authorized
connection and allowed network access. The bounded cleanup exception does not apply
to analysis or other integration errors.

For a successful AI meal edit followed by a rejected Fitbit update, retain the
edited nutrients and a saved Fitbit error. Verify nutrient
details expose Retry before and after process restart. Daily Nutrition shows only a
small Fitbit badge beside meal time while linked: red when unsynced and teal when
synced; disconnecting hides it immediately. Cards and automatic notifications must
not show Fitbit error paragraphs or failure popups. The meal-analysis notification
reports the saved meal. Retry sends the current saved meal
without another AI call. Hold an upload open and tap Retry twice before its UI
state updates: only one request may be sent, with no duplicate log or cleanup intent.
While an upload is held, save different nutrients. The newer edit must retain its
own pending handle, wait, then update the returned remote ID without a second
creation. Test an older failure, rejection of the newer update, and cancellation
while queued: only explicit Retry resumes a cancelled/failed newest payload.
Verify nutrient-editor saves and favourite quick logging commit their handles before
invoking the sync service. Reopen the database after cancellation and confirm no
failed sync restarts automatically; disconnected favourites keep normal local logging.
Reject an editor/favourite sync after saving: its feedback must confirm the local save, while navigation and the saved detail
retry remain usable.
A delayed older failure must not overwrite a newer sync
success; cancellation retains a retry handle. Backup/import retains the error with
a fresh attempt identity and sends no request automatically. Use mocked remote
responses for rejection/race tests; a disconnected emulator verifies visible retry
and persistence without contacting Fitbit.

For affected failure paths verify one attempt, useful error, retained input and
explicit user Retry. Startup, connectivity and reopening must not retry failed work.
Notification taps must read saved status: incomplete/failed meals open today's
Nutrition; successful meals show saved nutrients. Confirm cancellation/deletion does
not allow a stale job result to revive an item. Use [TESTING](../../TESTING.md) for
deterministic generation/race assertions that UI smoke cannot establish.

For AI targets, submit a valid profile and verify immediate return to Nutrition
Targets with background progress. Navigate elsewhere and close/reopen Petu; work
must finish independently with the pinned model. Reject the AI request and verify
current targets stay unchanged and explicit Retry is available. Change from an
online model to a downloaded local model before Retry; the new attempt must pin
the current local choice, never send the profile to the previous provider, and keep
the failed job unchanged when the new local choice is not downloaded. Interrupt a running
worker, restore an encrypted archive with pending work, and verify a fresh job ID
fences the old result. Edit targets during calculation; the late result must not
overwrite them. Deny notification permission and confirm calculation still works.
The input form must show brief reference-only/doctor guidance.

For captured notifications, cancel Track transaction without changing records or
formats; choose This message and verify only one message is tracked. Choose Future
matches for a synthetic bank format, then post a new message from the same source
with changed amount/date/reference/recipient. Verify fresh values, no duplicate
transaction on redelivery, and no old-history replay. A different app or format must
not match. Disable capture consent and verify a saved format cannot bypass it.
Remove the format in Tracked apps; verify it survives backup/import beforehand and
no longer forces tracking afterward. Spends must show no budget controls or summary.

## Downloaded local-model scenarios

`scripts/local-model-functional/run.py` exports the **compiled production** catalog,
prompts, task schemas and output limits. Its Java validator uses each task's actual
serializer with the same unknown-key policy as `LlmService`, followed by the
production meal normalizer used by the worker/edit flow. Build the current
Nutrition/Finance sources first; never export old class files after changing code.
Use an isolated Python environment with the adjacent pinned requirements and a
scratch directory outside the checkout. Keep model weights and raw synthetic
outputs outside Git and releases; share only the safe result rows/checksums.

```bash
./gradlew :app:assembleDebug
python scripts/local-model-functional/run.py --work-dir /path/to/scratch --export-only
python scripts/local-model-functional/run.py --work-dir /path/to/scratch --download-only
python scripts/local-model-functional/run.py --work-dir /path/to/scratch --temporary-cache
```

The downloader uses the compiled catalog's immutable URLs and verifies SHA256.
It retains partial files for explicit resume, requires a matching HTTP range, bounds
download sizes and stops on failure. Preserve inherited proxy/CA trust. `JAVA_HOME`
and `GRADLE_USER_HOME` must identify the build's JDK/cache. Never run native engines
concurrently with Gradle verification. Each native case has its own process and a
bounded test deadline, with no automatic app retries or paid provider calls.

The default host run passes the documented `:nocache` sentinel to disable optional
packed-weight disk caching. A nonexistent directory is not an uncached setting: the
SDK still configures caching and its load/save behavior must not be assumed. That is a test configuration, not the app's writable `cacheDir`.
For an allocation failure, rerun the affected model with `--cache-root /path/to/cache`
and enough cache space before judging compatibility: sharing packed weights between
Phi's prefill graphs materially reduces initialization memory. A tmpfs cache still
consumes RAM. Record cache mode, address-space limit and peak RSS; a host resource
limit or memory kill is a blocked setup, not evidence that the artifact cannot run
on Android. `--address-space-gib` changes only the isolated test's virtual limit.
For the final offered-catalog run, use `--temporary-cache`: each model gets a fresh
writable cache shared across its cases and disposed afterward. Only that newly owned
scratch cache is removed; downloaded weights, previous caches and all evidence stay
intact. This needs room for the largest model's packed cache, rather than all models'
caches together. Do not change cache/resource settings silently between result rows.

Before the Gemma photo case, download the pinned public fixture
[apple.png](https://github.com/google-ai-edge/LiteRT-LM/blob/v0.17.1/support/preprocessor/testdata/apple.png)
into the scratch directory as `photo.png`; expected SHA256 is
`2ad6b3536f9973baf28594b7ce3f96f641ce962cdf31399558a6d432c8f8c25f`.
It shows apples, with no owner data. The photo request uses the original
image bytes and intentionally has **only an image part**, and all instructions in the system prompt, matching Nutrition's worker.

| Scenario | Assert |
| --- | --- |
| Captured spend title/category | Current synthetic Swiggy merchant and FOOD_DELIVERY, not an account/balance/fee. |
| Saved rule and another amount | Current INR150.50/225.75 produces 15050/22575 minor units, correct debit/category/merchant; no reuse of previous numbers. |
| Text meals | One egg plus a cup of rice, and the exact regression input `two eggs`, yield complete typed nutrients and plausible calories/macros. |
| Explicit AI edit | Change one egg to two; amounts change, rather than merely returning the old meal. |
| AI targets | Synthetic adult profile yields complete typed goals with plausible calories/macros and consistent energy. |
| Gemma photo | Image-only apples produce complete typed nutrients, an apple title and plausible totals. Other offered models must report the expected text-only restriction. |

Keep execution failures, timeouts, schema failures, production-serializer failures
and quality failures separate. Passing JSON is insufficient. Record source/input
hashes, model hashes and measured per-case times. Linux CPU results exercise real
downloaded models and contracts but do not certify Android/S24 quality, memory or
latency. Preserve the emulator SIGILL guard; supported Android execution remains a
separate acceptance run. Rerun affected live cases after fixing a measured failure,
and rerun the full offered catalog on the final inference contract.

## Evidence and completion

Record each flow as passed, failed or blocked with a short observation. Fix real
findings and rerun the changed flow on the rebuilt APK. Inspect focused crash logs.
Keep a compact result table in the PR and Notion acceptance chapter.

UI PRs embed actual before/after screenshots with identical synthetic data, window,
theme and font scale. Match scroll positions and name relevant scrolled states.
Never commit screenshots to the repository. Upload them directly in GitHub's PR
editor and embed them in the description; do not upload routine PR pictures to
Notion or substitute external gallery links. Report an unavailable direct-upload
capability rather than picking another host. Avoid expiring signed image URLs. Verify PNG decoding and
inspect them directly if a client preview pane fails. Do not use generated mockups.
Stop the emulator when done. Hosted verification remains pending until the latest
ready head passes; local emulator success is not permission to merge.
