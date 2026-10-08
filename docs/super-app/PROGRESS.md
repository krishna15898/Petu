# Super-App Progress Tracker

**2026-10-07 minimal test/security docs and bounded parallel unit tests:**
`TESTING.md` defines one concise regression matrix and change-dependent phone checks;
`docs/threat-model.md` gives security review current boundaries/accepted limits.
The 9m34s unit-job baseline is mainly configuration/compilation, not ten minutes of
suite execution. Android tests now opt into two forks on the existing two-worker
runner; TestKit stays serial, with no extra Actions jobs or dropped tests. XML
summaries report counts/suite durations without rerunning anything. Local preflight
and all 335 Android/build-logic tests pass with the two-fork setting and strict
configuration caching (1m17s, compiled outputs already up to date); 27 CI-helper
**tests and actionlint pass. Latest-head hosted verification/timing remain pending.
 shared controls, rule prompts and model capability UI (branch `fix/shared-form-controls`):**
Owner follow-up unifies field-width selection menus, visible themed actions and
inline editable rows across the shell/Nutrition/Spends/Period. Spend amount/title
select their full value on initial focus and use full-height hit areas. Root shell
insets are consumed before child screens; embedded Scaffolds do not duplicate them.
Rule Enabled/Save/Cancel alignment is fixed; concise editable rules are combined
with stable base instructions and exact matching format on every analysis. Only
exact old app boilerplate is compacted in editor drafts; saved revisions/custom
prose/backup schema remain intact.
Local rows show a full tinted download-progress background and icon actions with
capability labels. Native Gemma 4 E2B now sends ordered text/JPEG content through
LiteRT-LM 0.17.1 CPU vision; other local models disable camera/gallery with text/voice
still usable. Account sign-in is removed per owner choice; API-key access remains,
without implicit replacement of stored account/local selections. Import replacement
requires eight password characters and all production notifications use Petu's
alpha-only small icon. Component/inset/capability rules are saved in AGENTS, the
Petu skill and shared/feature ADR docs. Review caught a text-part requirement that
rejected Nutrition's actual image-only photo payload; the adapter now accepts it,
with positive/negative capability regression coverage and a durable caller-shape
testing rule. Review also widened the calendar-header audit: selector/navigation
groups now wrap on narrow screens/large fonts instead of clipping trailing controls,
with weighted selector text and RTL-aware arrows. All 339 retained Android/build-logic tests pass (zero failures/errors/
skips), as do full local lint and source compilation. The review fix passes
preflight plus all 58 AI tests and AI lint; the calendar follow-up passes preflight
and design-system lint. Final hosted verification is pending. Phone geometry,
status icon rendering and native Gemma photo quality/memory/latency remain unverified.

**2026-10-07 retired mini-apps and Actions budget (PR #126):**
The owner removed Todo, Notes and Net Worth/Investments from all shipped code and
build registrations, superseding the former hidden-feature preservation policy.
Source, tests, Room schemas, feature specs/ADR, listeners/receivers, tints and CI
route sentinels are removed. The build now includes 15 Android modules with all
retained tests/compile/R8 checks. Upgrade cleanup cancels only old reminder/FD
work, the old reminder alarm/channel; older archives still restore retained domains
and new exports omit retired data. Local preflight passes (25s, 408 tasks versus
the prior 492-task graph; timings are not comparable cache benchmarks). Final local preflight and all 331 retained-module/build-logic unit tests pass,
as do seven-module lint, 25 CI helper tests and workflow validation. Hosted unit
checks passed on cdc063ae, but that run was cancelled after three new review findings:
nearby failure gates now survive process restart (device-local, Retry-only reset),
Fitbit create-log 401 expires the token without replay, and upgrade cleanup deletes
known retired stores/sidecars and consent files while preserving retained data and
requesting backup. All 335 unit tests and final local preflight pass (27s combined), as does local
lint for the three newly changed modules (43s). Final hosted run 37650539219 passed on 2c025b27; PR #126 is merged. All earlier rule,
analysis-state, provider and Nutrition UI/notification changes remain included.
The old managed submission still needs its owner-only UI switch: explicit approval
was granted, but the Actions disable API returned 422 and did not change it.

**2026-10-07 fail-fast errors and merged-PR review follow-up (branch `fix/fail-fast-errors`):**
reviewed merged PRs #123/#124/#125 (no findings on #125). Analysis rules preserve
literal merchant digits, generalize only the parsed occurrence, select corrected-field
owners, create format rules for merchant amount corrections, reject missing-origin
suggestions, ignore deselected amount directives, and show each spend's actual
applied revision even after deletion.
ChatGPT login retains identity-only success, avoids forced consent on routine
reconnect, honors earliest refresh time, finishes/checkpoints token rotation despite
caller cancellation, clears revoked credentials and resets registration on sign-out.
Automatic error retries are removed from analysis workers, local JSON repair,
download recovery, backup export, Fitbit API replay, duplicate capture callbacks,
and nearby sharing. Explicit Retry remains; new work does not reset other failures.
Import preserves failed state/errors and invalidates old worker generations.
PR review also preserves valid sessions after rejected reconnect codes, selects
correction owners from applied spend snapshots, retains legacy numeric-merchant
format compatibility and keeps new shares eligible after another transfer fails.
The spend editor follows live analysis results without replacing unsaved edits,
shows one analysis/review state at a time, explains retained parsed fields after AI
failure and offers Re-analyse transaction. Rule editing now shows name, format with
Edit format, full editable prompt and enabled state; all fields/format matching
are the defaults, without sender/source/scope/priority/example/test controls.
Back while typing dismisses the keyboard and clears focus while retaining the rule
editor. Explicit edits save new revisions; backups/historical snapshots stay intact.
AI Models now groups account/API-key access under ChatGPT, alongside Gemini and
Claude, with explicit authentication choices inside ChatGPT. Daily Nutrition asks
before deleting incomplete analysis and gives failures an aligned Retry button with
a refresh icon. Meal notifications read current saved status: incomplete/failed
meals return to today's page; completed meals open their saved nutrient values.
Automatic-backup errors persist on the device and expose Retry backup. Fitbit
checks expiry before a later user attempt, surfaces sync errors and never replays a
failed request. A failed synced-meal deletion keeps its local record/log id for explicit
Delete retry; mixed corrected fields retain the sole applied rule owner. HTTP/stream quota guidance agrees; empty merchant captures are safe;
failed nearby probes show persistent Retry guidance without blocking other peers.
PR #126 was returned to draft and superseded run 37642880231 cancelled while
merging PR #128/current main. Development now defaults to locally verified batches,
one push before review readiness, and cancellation on returning to draft; full
latest-head checks and safe main publication remain required. The replacement
dependency submission's first main run 37643042077 succeeded; old managed jobs
remain a separate repository-setting switch (approved; Actions disable API returned 422).
Standing fail-fast, Actions-minute and ongoing PR-review/retention preferences are recorded in
AGENTS.md and the Petu skill. Local compile preflight, lint for the seven changed
modules and all 282 targeted unit tests pass (AI/backup/Fitbit/Finance/Nutrition/app: 56/13/8/184/19/2, no failures,
errors or skips). After merging PR #128, strict-cache preflight passes (1m36s),
all 282 targeted tests pass (30s), and all 25 CI helper tests plus actionlint pass.
The PR stays draft until the completed batch is pushed; latest-head hosted CI and
real account/phone acceptance remain pending.

**2026-10-07 strict configuration cache and filtered dependency submission
(PR #128, merged):** typed build-logic verification tasks replace
execution-time Project/script access. TestKit regressions prove cached source
checks detect new unsafe files/placeholders and dependency edits invalidate the
model for core, feature and miniapp boundaries. CI unit tests include these tests.
Lazy variant output providers preserve manifest/BuildConfig versions across reused
configurations; hosted artifact metadata must match the planned version. Separate
AES-encrypted configuration caches use a dedicated repository secret and key/input
namespaces, excluding Gradle's default keystore from home-cache uploads. Missing
secret/forks use local/per-job caching only. A new all-module dependency submission
workflow is restricted to main dependency/build-input changes or manual dispatch,
with no compilation/tests and configuration caching explicitly disabled. Local
strict reuse/version/baked-input tests, preflight (1m58s), all 344 Android/build-logic
tests (1m28s, repeated graph 1s) and 25 helper tests pass. Hosted run
37638047372 passed on `af20995b`: unit 8m54s, APK 18m17s, aggregate 4s. This
first build-logic run was slower than PR #127; no hosted speedup or cross-run
configuration-cache hit is claimed. The owner chose per-job caching for now,
without adding an encryption secret.
The integration cannot inspect repository secrets (403). Automatic approval review
rejected disabling the managed workflow before the replacement is established;
it remains active, and switching it requires explicit approval once the merged
replacement has successfully submitted a dependency snapshot.


**2026-10-07 parallel CI and local-only lint (branch `ci/parallel-verification`):**
PR verification splits all-module unit tests from debug/androidTest/release-R8
builds, with an always-evaluated `verify-pr` requiring both to succeed. `verify`
combines those gates for main fallback/manual local verification. Hosted lint,
including implicit release lintVital, is removed; `bash scripts/lint.sh` runs
all-module `lintLocal` explicitly. Shared Android setup keeps one cache provider;
APK builds alone save Gradle state, and unit tests cache Robolectric runtime jars.
Docs-only runs still skip Android setup; drafts wait for review readiness. Candidate
provenance/signing/promotion remains intact. Local preflight passes (1m44s, 381 tasks from cache); 19 helper tests, actionlint
and YAML/shell checks pass. Dry-run graphs account for all 18 Android modules and
confirm no hosted lint. Full hosted run 37613619044 passes on implementation head
`a24834c5`: 8m41s elapsed, 11m25s total verification runner time; unit 2m46s, APK
8m35s, aggregate 4s. LEARNINGS/CI audit record the source/cache comparability limits.
Latest PR checks remain authoritative for subsequent documentation revisions.

**2026-10-06 remembered spend analysis rules (branch `feat/spend-analysis-rules`):**
captured-spend corrections now offer an explicit remembered-rule review after
saving; choosing Just this spend no longer silently teaches a category preference.
Spends settings includes Analysis Rules with full editable generated prompts,
source/sender and format/merchant scopes, affected fields, priorities, version
review and read-only background AI previews. Preview notifications reopen the
persisted draft and reattach to its result after process recreation. Per-field precedence lets amount
extractors coexist with merchant category preferences. Changing message amounts,
dates, labelled references and numeric title values stay dynamic; OTP-only
notifications remain rejected. Finance Room v13/backup v9 persist rules, immutable
history, capture origin and exact pending-spend prompt snapshots. Temporary preview
state is excluded from backups. Rule mutations schedule automatic backup, and worker
writes are guarded atomically against explicit edits/restore, and restored pending
jobs receive fresh generations while retaining their model/prompt snapshots. Migration, rule
matching, amount selection, prompt execution, versioning and backup regression tests
are added. The rule response schema uses scalar provider types compatible with
Gemini; unselected empty/zero response values are ignored. Local compile preflight,
Finance lint and 148 Finance unit tests passed.
Updated against merged ChatGPT sign-in and transaction filters on main; account
limits stop automatic retries in both rule and ordinary enrichment without weakening
atomic generation guards. Worker regressions cover partial account failures,
retryable outages and concurrent edits. Latest-head full hosted release-R8
verification is tracked on PR #123. The combined branch passes local preflight
(46s), all 225 AI/shell/Finance/Nutrition tests (49/1/161/14, no failures or skips),
and all 18 CI/release helper tests; the
physical-device rule-edit/AI-preview/navigation pass remains unverified.

**2026-10-06 transaction dates, spacing and account filters (PR #125, merged):**
recent and all transactions share a dated row with more vertical spacing, full-width
titles, signed amounts beside the category, and separate review/analysis and split
details. All transactions has Category on the left and Account on the right; either
filter can be used alone or combined with the other and search. Account choices
observe friendly-name changes, retain archived accounts and include No account.
The selected-month recent list, category drill-down and multi-select deletion remain
intact. Filters are temporary screen state, with no durable-state/schema change.
Seven focused filter regressions are added. Local compile preflight, Finance lint and
all 129 Finance unit tests passed. Full hosted verification is tracked on the PR;
narrow-screen/large-font layout and dropdown/selection touch behavior need a phone pass.

**2026-10-06 ChatGPT account provider (PR #124, merged):** added a native system-browser
Sign in with ChatGPT option alongside OpenAI API keys. Eligible granted account
models route through the shared global selection and streaming Responses, including
pinned background jobs. PKCE/OIDC verification, encrypted renewable credentials,
refresh checkpoints, explicit background consent, sign-out/revocation, model
discovery and account/plan-limit guidance are covered in ADR-011. Credentials and
consent are deliberately excluded from backups; selected model IDs remain covered.
No Free-plan entitlement is promised. Local preflight passes (42s), and all 186
AI/shell/Finance/Nutrition tests pass (49/1/122/14, no failures or skips). Full
hosted CI passed on `4b069b7e`; physical-device/real-account acceptance
remains pending.

**2026-10-06 main Settings revert (follow-up to merged PR #121):** at the owner's
request, restored the grouped "Open Nutrition settings", "Open Spends settings"
and "Open Period settings" rows. Each opens the existing feature-owned settings
page. Removed the shell's inline-content contract and feature registrations; AI
routing, symptom logging, notification destinations and local-model additions
remain as merged in #121. Latest-head preflight and full hosted CI are required;
physical-device navigation acceptance remains pending.

**2026-10-06 device-feedback bundle (PR #121, merged):**
expanded the open notification-deep-link PR with the latest device feedback. Finance
AI title/category tasks now honor the app-wide selected model instead of forcing
`LOCAL_ONLY`; both online and downloaded local selections use the generation-safe
background worker. Normal tasks ignore legacy per-task overrides; explicit retries
capture the current selection. Spends copy is provider-neutral
with an updated capture/privacy disclosure. Period symptom logging is now
history-first with a **Log symptom** modal, draft-only multi-select tags, and one
explicit Save that atomically replaces the day's tags + note, retains surviving row
IDs, and schedules one automatic backup. Cancel writes nothing, and save failures
leave the draft available for retry; calendar logging opens the modal
directly. The shell renders Nutrition/Spends/Period settings content inline instead
of “Open … settings” rows. Notification destinations now also cover Todo reminders,
nearby-sharing foreground UI, and local-model download notifications in addition to
Nutrition/Spends analysis. The local catalog adds pinned public LiteRT-LM bundles for
Google Gemma 4 E2B and Microsoft Phi-4 Mini plus SmolLM2 360M. Artifact revisions,
checksums, size metadata and CPU compatibility are documented in ADR-004; phone
inference and speed comparisons remain untested. Model-routing, queued-model backup,
symptom draft/save and transactional rollback regressions accompany these fixes.
GitHub and previously blocked dependency downloads recovered after restarting the
cloud environment. PR #120 is closed at the owner's request; this work stays in
PR #121. Local preflight and all 199 AI/Finance/Nutrition/Period unit tests now pass
(28/122/14/35, no failures or skips). Robolectric's cloud download lock/cache uses
writable workspace paths through an external Gradle init script; no repository
dependency or test assertions were weakened. Full hosted CI passed for the
consolidated head `313a9908`; physical-device acceptance remains pending. The
inline main Settings layout was subsequently reverted at the owner's request
(see the follow-up above).

**2026-10-02 device-feedback polish (PR #119, verification pending):**
applied the latest real-device UI/flow feedback across the shell, Nutrition and
Spends. Settings is grouped into General/Nutrition/Spends/Period entry points with
bottom-nav icons; rounded card press feedback is clipped correctly; Period's
next-period pill handles wrapped text. Nutrition target dropdowns are neutral white,
manual target values use the same inline editing treatment as meal nutrients, date
picking highlights days containing meals, and text/voice/photo analysis now uses one
durable pending-meal WorkManager path for both online and local providers (with
cancel/delete and generation-safe writes; local text-only models still reject photo
capture before queueing). Spends now has one settings hub with Captured notifications,
Accounts and People & sharing, moves capture-history deletion into the audit screen,
removes Accounts from home, scopes recent rows to the browsed month, supports month
swipes, puts day/month on transaction-list rows, simplifies editor field alignment and
timestamp presentation, and converts explicit foreign-currency captures to INR while
retaining the original amount/currency. Backup passwords are requested only when
enabling automatic backup/importing/exporting, and manual export can choose the saved
password or a new one. AI model choices were refreshed for current Gemini/OpenAI/Claude
tiers and local rows now show size/proportional progress. Full latest-head Android
preflight/lint/unit/debug/release-R8 CI is still required before merge; no green result
is claimed yet.

**2026-10-01 legacy-backup CI fixture correction (PR #118):** hosted preflight
and lint passed, including the SDK 29 notification regressions. Finance unit tests
then caught the timestamp-compatibility test restoring a sender's pending split onto
its recipient's identity, which correctly violates distinct-participant validation.
The legacy v7 payload now restores on the original owner's identity, isolating the
missing nullable category timestamp contract. Dedicated fresh-install split-rebind
tests continue to cover identity migration. Full latest-head CI remains required.

**2026-10-01 Android 10 notification compatibility (PR #118):** the normalizer
compile fix passed hosted preflight. Full verification then caught grouped-notification
capture calling Android 11's framework bundle decoder despite Petu's Android 10
minimum. Notification body extraction now uses AndroidX Core's public MessagingStyle
extraction API for current/historic messages, preserving InboxStyle deduplication and
title/expanded-text fallback. SDK 29 Robolectric regressions build real messaging,
inbox and expanded-text notifications against the production extractor. Full
latest-head lint/unit/debug/release-R8 CI remains required before merge.

**2026-10-01 hosted CI resumed (PR #118):** after the UTC allowance reset,
run 36781526827 attempt 2 allocated a normal hosted x64 runner and passed the CI
helper tests/setup. Compile preflight then found an invalid package-qualified
callable reference in `SharingRepository.receiveSplit`'s custom-category cleanup.
The receiver now references the imported top-level normalizer directly, preserving
its existing normalization and replay/backup behavior. Latest-head preflight,
lint/unit/debug/release-R8 verification remains required; no green result is claimed.

**2026-09-30 hosted CI follow-up (PR #118, still unmerged):** the branch already
uses standard hosted x64 runners and its single-job CI redesign; `main` still has
the older workflow until merge. Audited the current branch and hidden features,
aligned root/playbook instructions with `.github/AGENTS.md`, and recorded live
runner failure evidence and cache limitations in
[CI-AUDIT-2026-10.md](CI-AUDIT-2026-10.md) and LEARNINGS.
Todo/Notes/Net Worth remain compiled and checked to preserve shipped backup/data
contracts. A failed-job retry of run 36778599071 still had no runner and no steps;
latest-head Android verification remains externally blocked, not CI green.

**2026-09-30 Spends capture/category follow-up (PR #118, awaiting verification):**
Capture & notifications exposes all messages received from allowed notification
sources, including detector skips, with explicit Track as transaction and Open
transaction actions. Grouped messages are captured separately; this cannot backfill
the historical SMS inbox. Categories use a dismissible searchable bottom sheet,
substring matches, and an Add new category action at the end. The first four distinct
categories follow last explicit use, with the rest alphabetical; editing an older
transaction updates recency independently of its Date. Search keeps that order.
The picker clears editor focus on open and hides the keyboard on dismissal, and its
list shrinks with available sheet space. Finance Room v11 adds the nullable category
use timestamp after v10's custom labels/source names. Backup v8 retains this metadata,
custom categories and untracked captures; older backups default the timestamp to
null. Migration, ordering/search and backup regressions are added. Hosted Actions
run 36778599071 failed before runner allocation (runner_id 0, no executed steps);
Android compilation/lint/unit/R8 plus physical-device layout checks remain pending.

**2026-09-28 split/Nutrition/model-download device-feedback follow-up (branch
`fix/split-amount-nutrition-downloads`):** Spends split creation and sender-side
revision editing now support exact rupee/paise amounts in addition to equal and
percentage modes. Amount mode keeps every paise exact and recomputes the final
participant's amount after every keystroke so the shares always close against the
original expense. The existing revision/outbox protocol is unchanged: an amount edit
still creates a new replay-safe split revision.

Nutrition meal detail/edit rows now force known nutrients back to Petu's canonical
short units (`g`, `mg`, `mcg`, `kcal`) and render the unit column on one line,
including for historical meals that stored verbose model-produced units. The checksum
audit also found four genuinely stale catalog entries: Qwen3.5 0.8B, Qwen3 Mixed INT4,
LFM2.5 1.2B Thinking, and SmolLM3 3B had been repacked upstream while Petu still
downloaded mutable `resolve/main` URLs with older hashes. Their SHA-256 values are
refreshed and every local-model URL is now pinned to an immutable upstream commit;
a unit test prevents `resolve/main` from returning. Downloads additionally request
identity encoding, validate the server's `Content-Range` before appending a resume,
and retry a checksum-failed resumed download once from byte zero.

The requested non-blocking local text/voice meal flow is already the durable
WorkManager path merged in #116: it inserts a pending meal immediately, returns to
Daily Nutrition, and fills/notifies when inference finishes. This follow-up keeps that
path rather than introducing a second queue.

**2026-09-24 Codespaces verification follow-up (PR #117):** with hosted
Actions unable to allocate runners, a persistent Codespaces Android environment now
runs the same preflight/verify/release-R8 gates locally. The first real compile caught
four missing imports/nullability issues from #116; those are fixed. The next full
unit-test pass exposed an older #114 regression test that incorrectly required
`EventLoopKt.processNextEventInCurrentThread` while the pinned LiteRT-LM 0.17.1
runtime itself declares kotlinx-coroutines 1.11.0. The test now verifies the resolved
1.11.0 runtime marker instead; the actual crash prevention remains the direct
ByteReadChannel-to-file downloader path that avoids the removed internal event-loop
bridge.

The same local gate then exposed Android 13+ notification lint failures in the new background workers; Finance/Nutrition completion notifications now explicitly tolerate permission revocation and both feature manifests declare their data-sync foreground-service permissions.

The same PR now also folds the latest Spends transaction-screen feedback into one
editor layout: normal, sent-split, and received-split transactions use the same field
geometry, while write permissions remain ownership-aware. Transactions preserve and
show the original capture/creation timestamp separately from the editable Date. Sender
split allocations are editable for the existing participant set through versioned
revisions; every revision gets new transfer ids, prior allocations plus applied
timestamps stay in the shared split history, receivers apply only newer revisions,
and delayed older revisions are acknowledged without rolling the ledger backwards.
Finance Room moves v8→v9 for the original timestamp field and finance backup moves
v6→v7; migration, replay, and backup regression coverage is included.

**2026-09-22 durable local-AI background processing (branch
`feat/async-local-ai-processing`, PR #116):** real-device testing confirmed the
new small local models work but are too slow for screen-blocking text workflows.
Nutrition typed/voice analysis now persists a pending meal immediately, displays it
in Daily Nutrition without nutrients, and finishes the pinned local-model request in
foreground WorkManager. Completion updates the same meal, updates daily totals, syncs
Fitbit when connected, and posts kcal/protein/carbs/fat when notification permission
allows; failure remains visible with Retry. Online Nutrition text keeps the existing
synchronous preview flow, favourite meals bypass AI, and image input is never queued
to the text-only local catalog. The photo capability failure screen is now a centered
actionable card that points back to text/voice or a vision-capable online model.

Finance keeps deterministic parsing/dedupe/account creation synchronous and persists
the transaction first, then queues local-only title/category enrichment when a
downloaded local model is available. Spends surfaces pending/running/failed state and
completion updates the existing row rather than delaying transaction creation.
Nutrition/Finance jobs pin an exact model plus a job-generation id; unique work names
include that generation and workers re-check it before writes so retry/import/process
death cannot let stale WorkManager output overwrite newer/restored data. Pinned model
execution still enforces `LOCAL_ONLY`, and `LocalLlmProvider` serializes inference
across feature workers. Pending state participates in backup/restore and restore
requeues it. Runtime notification permission is requested contextually but denying it
does not block the job.

Room migrations are Nutrition v5→v6 and Finance v7→v8; migration/routing/policy
regressions are updated. The same PR removes the duplicate nested system-bar inset
from Spends > Sources and replaces the obsolete AI-authentication copy that told
users to edit an API key in Settings (that screen no longer exists) with model-selection
guidance. Hosted GitHub Actions jobs are currently failing before a runner starts, so a
real Android compile/lint/test/R8 run plus process-death/background/device validation
remain required before merge.

**2026-09-22 backup/Nutrition/Period device-feedback follow-up (PR #115):** manual backup import/export
stream work now runs on `Dispatchers.IO` so the Backup & Restore progress UI keeps
animating instead of freezing the Compose main thread, and terminal import/export
state is cleared before the snackbar is shown so “Processing…” disappears as soon as
the work actually finishes. Nutrition capture remains fully usable without camera
permission: inline text analysis, gallery upload, and saved meals are available before
the user opts into the camera. Local-AI meal output is normalized to canonical
nutrient rows, bogus rows such as `name` are discarded, macro-impossible low calorie
totals are corrected, and prompts now include portion/macro sanity anchors for small
local models. The meal detail footer now uses two equal adjacent date/save pill
actions. Nutrition capture now also supports **voice meal entry** through
Android's system speech recognizer; the first usable transcript is sent directly
through the existing text nutrition-analysis task, avoiding a second AI path and a
new Petu-owned microphone permission.

Period detail screens drop their duplicate nested Scaffold top inset; symptom notes
are explicit-save-only (tag selection no longer commits the typed draft, successful
save clears the field), Save note is right-aligned using the shared primary pill,
cycle-history dates use readable `d MMM` / `d MMM yyyy` formatting, and the shared
outlined pill style now carries a light theme-tinted background for consistent button
treatment across mini-apps.

**2026-09-21 post-#113 device fixes (PR #114):** a real Samsung device exposed a
LiteRT-LM 0.17.1 runtime ABI crash during local-model download
(`NoSuchMethodError: processNextEventInCurrentThread`). Petu was still pinning
kotlinx-coroutines 1.8.1 while LiteRT-LM 0.17.1 requires coroutines-android 1.11.0;
the runtime is now aligned to 1.11.0, `:core:ai` explicitly depends on the Android
artifact, the downloader avoids Ktor's blocking channel-to-InputStream bridge, and
regression tests cover the required ABI plus direct/resumable file streaming. AI
Models also drops the nested-Scaffold bottom inset that left visible dead space and
now surfaces the real download error text.

The same follow-up adjusts shared-transaction details: received shares show plain
read-only detail text instead of disabled outlined fields; the original sender can
edit title/category/account/date/private note while the committed split
amount/direction remain fixed. Metadata edits refresh only never-attempted pending
transfer payloads; once delivery has been attempted, the stable transfer payload is
immutable so ACK-loss retries cannot become conflicting replays. Delivered recipient
records are never rewritten. The repository agent
docs now also define one mandatory AI-agent change loop and require future-relevant
rules/invariants/preferences to be retained in durable agent/docs files in the same
PR.

**2026-09-21 calendar/navigation follow-up (PR #113, merged):** the shared
`PetuDatePickerDialog` is being replaced with one consistent white calendar surface,
a theme-colored “Select date” heading, separate scrollable month/year selectors, and
direct previous/next-month controls. Because the picker stays in
`:core:designsystem`, Nutrition, Todo, Spends, Period, and Net Worth all inherit the
same behavior. Daily Nutrition also gains one-tap Today and Yesterday shortcuts plus
a Past date button that opens the shared calendar (past-only for that screen).

**2026-09-21 follow-up (branch `fix/backup-integrity-split-ui-local-models-dashboard`):**
audited durable state across every mini-app and made automatic backups converge after
successful Room/DataStore mutations, including Finance split outbox/receipts and
Investments capture consent. A fresh-install Finance import now preserves pending
outgoing splits by rebinding them to the new installation identity instead of
dropping/permanently pausing the queue; the peer must save the new installation
again before delivery. Root AGENTS.md now makes backup/export+import coverage a
standing requirement for every future persistence change.

The same follow-up unifies split/non-split transaction detail layout, removes stale
pairing-code copy, tightens Home (no username under Petu, equal paired cards, clearer
Period wording, visible mini-app launcher section), and updates local AI: LiteRT-LM
0.17.1, Qwen3 0.6B Direct/no-think (~332 MB), and Qwen3.5 0.8B text. Finance
categorization/title extraction are now hard `LOCAL_ONLY` with router tests that
prevent online overrides/fallbacks. Durable background local-AI execution is noted
as roadmap P15 only if real-device latency is still unacceptable. CI and a physical
Samsung S24 local-inference/backup round-trip remain required before merge.

**2026-09-20 device-UI feedback follow-up (PR #110):** applies the latest annotated
phone screenshots across Spends, sharing, profile, and backup/restore. Spends is
monthly-only in the visible UI, centers the period total, makes category rows open
the filtered transaction list, keeps Recent transactions/View all aligned, and now
owns pending shared-expense delivery status instead of the app-wide People screen.
People & sharing is reduced to profile/pairing/saved people with a same-Wi-Fi pairing
guide and a clickable Edit profile card; technical install/security-key copy is
removed from the profile and pairing flows. Backup passwords are requested in the
action that needs them instead of living as a permanent field on the page. The split
dialog now reserves equal leading space for every participant row. Weekly aggregation
is explicitly deferred to roadmap P14, and the repo's standing UI-copy rule now keeps
routine implementation jargon out of user-facing screens. CI plus an on-device
visual/navigation pass are still required before merging this UX batch.

**Additional device feedback folded into PR #110:** primary pill CTAs/date buttons
and FABs now use the selected theme accent instead of hardcoded dark ink, so controls
such as Nutrition's Today/+ and Spends' date/save actions follow the same theme as
the shell. Shared-expense private notes are read-only in a soft surface by default;
Add note/Edit note explicitly enters editing instead of always showing a text field.
The split-dialog equal participant indentation fix remains part of this PR.

**2026-09-20 release/dependency workflow follow-up:** #99's artifact-only
post-merge publication is being corrected so merged PRs again create discoverable
GitHub Releases without restoring the duplicate Gradle build. PR CI resolves and
builds the intended SemVer; merge promotion signs/reuses that candidate and creates
the `vX.Y.Z` tag + generated release notes. Petu already has semantic history
through `v2.10.1`, so the first automated release continues from that line instead
of resetting version numbers. Dependabot is also moving to one weekly Gradle + GitHub Actions
multi-ecosystem roll-up PR; the existing #100–#107 PRs predate that config and will
need closing/superseding after the roll-up config lands.

**Deferred product follow-up (2026-09-20):** add a first-run Petu welcome
tour plus independent first-open tours for each mini-app. Each tour should be
skippable, replayable/resettable from Settings without touching feature data, and
persist completion separately so seeing the shell tour does not suppress feature
onboarding. Tracked as roadmap P13; intentionally not part of PR #99.

## 2026-09-20 repo-audit hardening — PR #99

PR #99 rebases the repo-wide architecture/SDLC audit onto the post-#97 `main` and
implements the accepted recommendations without changing the two owner-deferred AI
policies documented in root `AGENTS.md`.

Landed on the branch:

- backup import is streamed/bounded, path-safe, duplicate-entry checked and rejects
  unsupported future envelope/domain versions before mutating feature data; new
  manual/automatic backups are password-encrypted PBKDF2 + AES-256-GCM `.petu`
  files while historical plaintext ZIP/JSON imports remain compatible;
- Nutrition's real Room v1→v5 migration history was reconstructed from Git, covered
  by Robolectric upgrade tests, and `fallbackToDestructiveMigration()` was removed;
- Finance capture marks failed work retryable instead of poisoning dedupe state, and
  fuzzy dedupe requires merchant identity when no account tail exists;
- same-Wi-Fi shared expenses pin a persistent cryptographic install public key,
  encrypt split payloads with ECDH-derived AES-GCM, and authenticate acknowledgements;
- the shell no longer imports Finance services/routes for global lifecycle/home
  composition; visibility and foreground hooks live on the `MiniApp` contract and
  `verifyModuleBoundaries` makes feature/core dependency rules executable in CI;
- AI tasks declare capabilities, image tasks fail clearly against text-only models,
  and malformed local structured output receives one bounded repair turn on the same
  local model (never an online fallback);
- local-model downloads preserve `.part` files for HTTP range resume, check free
  storage before starting, and discard corrupt partials only when needed;
- Compose state collection is lifecycle-aware across app/feature screens;
- PR CI builds/tests the synthetic merge ref once, including the unsigned release/R8
  candidate. The merged event promotes/signs that artifact when its Git tree exactly
  matches final `main`; any mismatch or direct-main push falls back to a full build;
- CI builds have monotonic run-number version codes. #99 initially published
  merged-main builds only as signed workflow artifacts; the 2026-09-20 follow-up
  restores automatic semantic GitHub Releases from those already-verified candidates
  without a duplicate build. Dependabot is consolidated into one weekly Gradle +
  GitHub Actions roll-up PR. README/CONTRIBUTING/SECURITY/CODEOWNERS/PR template,
  repository cleanup, migration coverage, and recursive reports are included.

**Explicitly not changed in #99:** build-baked Gemini/OpenAI credentials for
owner-produced builds; Finance's current "selected model is the model that runs"
privacy/default-model behavior.

**Still genuinely remaining after #99:** final `com.petu.*` package/application-id
rename (owner must choose the final id first); physical-device acceptance for nearby
sharing/foreground behavior, local LiteRT-LM inference, OAuth/navigation and release
installation; the two owner-deferred AI policy changes; roadmap P13 onboarding tours;
and any future general backend/sync work (still intentionally out of scope for a
local-first personal app unless a concrete requirement appears).

Living document — update this whenever a phase or PR lands. See `05-roadmap.md` for
what each phase means and `00-overview.md` for the overall architecture.


**2026-09-18 device-feedback bundle (PR pending):** shared compact `PetuDatePickerDialog` is now used across Nutrition, Todo, Spends, Period, and Net Worth editors; the selected accent now fills Material secondary/tertiary roles so mini-app controls follow Settings > Theme; dashboard/Spends duplicate shell insets were removed; the Spends dashboard summary is a donut chart; local-model downloads post success/failure notifications (plus in-app completion feedback); finance notification relevance now rejects credit-card/EMI/balance-transfer marketing; and a shared `ActionFeedback` stream gives long toast confirmations for explicit add/save/edit/delete-style actions across Todo, Notes, Period, Spends, Net Worth, and shell model/theme settings. On-device verification is still needed for exact picker sizing, notification permission behavior, and final dashboard spacing.


**2026-09-19 Spends follow-up (PR pending):** Nearby Spends splitting now discovers other foreground Petu devices on the same Wi-Fi via DNS-SD and lets a debit transaction be split by editable percentages with exact paise preservation; recipients get a local transaction and partial send failures leave the unsent share with the sender. The same change tightens finance ingestion so generated bills/amount-due notices are ignored, explicitly maps broadband/mobile/electricity-style payments to Utilities, gives needs-review transactions a specific missing-field explanation, keeps automatic-capture consent across upgrades/backups (including repair from existing captured data), and makes the shared compact date picker use one consistent surface color. Needs a two-device same-Wi-Fi smoke test after CI because peer discovery/socket delivery cannot be meaningfully verified in unit tests.


**2026-09-19 account UI naming-only follow-up (PR pending):** the Spends Accounts list no longer shows parsed/unknown balances, and the account dialog no longer lets users edit a balance. Tapping an auto-detected account/card is now solely for giving it a friendly name (e.g. `Account •9317` → `SBI Card`); the detected tail remains visible in the row subtitle and continues to drive future auto-matching. Parsed balance fields remain in storage for ingestion compatibility but are not part of the user-facing account UI.

**2026-09-19 reliable shared-expense/profile follow-up (PR #97, merged):** replaces the initial one-shot nearby split with a durable sender-share + outbox + receiver-receipt design; exact paise shares are committed before network delivery and fixed transfer IDs make reconnect/ACK-loss replay idempotent. Adds app-install IDs, editable local username/photo, saved people with private nicknames, offline recipient selection, delivery status, split attribution/original-message display, and best-effort WorkManager retries. Home now surfaces only Nutrition/Spends/Period, the standalone Apps page is a compatibility redirect, and the Home Spends card is monthly-total-only. PR #94's utility rules, generated-bill regressions and user category-learning behavior are incorporated while its older transient split-plan implementation is superseded. The same PR polishes Nutrition nutrient detail/edit parity, elastic list height, nutrient-specific overflow bars and text-only meal cards. CI and two-device Wi-Fi verification remain the release gates.

**Current phase:** none, and the autonomous loop has reached a natural pause point
(see below). P9a (`:feature:finance` ledger slice) and P11.6 (period backfill +
ovulation) landed (#46, #47); a bundle of app-experience fixes landed across
#46/#47/#50; baseline unit test coverage landed (#50) and was then extended to
every module with meaningfully-testable pure logic (#52, #53, #54). P8 was
attempted per user direction and hit a real toolchain blocker (see "Skipped/paused"
below). Picked up every unblocked, no-judgment-call piece of P10 in the meantime:
Room's `exportSchema = true` everywhere (#49), release build config —
minify/shrink-resources/signing (#51) — and the CI-additions items from the
verification strategy: `MiniAppRegistry` contract tests, `BackupEngine` round-trip
test, and per-module unit tests across `:feature:period`/`:feature:todo`/
`:feature:notes`/`:feature:finance`/`:core:integrations:fitbit`/`:core:ai` (#52,
#53, #54). P7 (`:feature:notes`) is code-complete (P7.1–P7.4). P6 (`:feature:todo`)
is code-complete (P6.1–P6.8). P5 (Backup v2) is also code-complete (P5.1–P5.3). All
of P5/P6/P7/P11 are still pending on-device verification (see "In progress" below).

**P8 (Local LLM engine) is code-complete as of this run** (#63 + #65 — see the two
`P8` rows in Completed below): the HTTP 403 a previous run hit
fetching Gradle 9's distribution turned out to be transient (a plain `curl -L` for
`gradle-9.6.1-bin.zip` returned 200 when retried), so the full Gradle 8→9/AGP
8→9/Kotlin 2.0→2.3.10/KSP/Hilt/Room toolchain bump landed, then `litertlm-android`,
`ModelManager`, a real `LocalLlmProvider`, and the Settings UI to drive downloads
all followed in the same run. Both CI-confirmed green for compilation
(`lintDebug`+`testDebugUnitTest` against the real Android SDK, not just this
sandbox's SDK-less config-phase check) - actual on-device inference (the roadmap's
airplane-mode smoke test) is still unverified, no sandbox here can download a
~1.5GB model or run one. The old enum-label speculation was removed and same-model local JSON repair is now
implemented in #99; real-device airplane-mode inference remains the outstanding P8
acceptance check.

**Why the loop paused here (historical - P8 is now unblocked and code-complete,
see above):** every remaining roadmap item is blocked on something this session
genuinely can't supply, not on judgment calls it's declining to make:
- **P10's identity rename** (`com.petu.*`) needs the owner to confirm the final
  package id first (explicitly deferred pending user input since the plan was
  drafted).
- **P10's `fallbackToDestructiveMigration` removal** needs real-device evidence of
  nutrition's installed schema version, which no sandbox can produce.
- **On-device verification** for P5/P6/P7/P9a/P11/P11.6 and the app-experience
  fixes bundle (nav bar, Fitbit crash fallback, Home/center-tab rewrite, CI secrets
  check) has been owed throughout this run (see "In progress" below) - this
  sandbox has no device or emulator to close it out.

**Skipped/paused:**
- **P8 (Local LLM engine)**: paused at the user's explicit request before any code
  landed, then picked back up (user direction: resume via LiteRT-LM). Investigation
  found Google's current docs (updated June 2026) confirm the MediaPipe LLM Inference
  API (`com.google.mediapipe:tasks-genai` — ADR-004's original pick, 2026-07-05) is
  maintenance-only, with **LiteRT-LM Android (Kotlin)** as the recommended path — that
  question is resolved in favor of LiteRT-LM. Two further blockers were found while
  actually wiring it in, verified by decompiling the real AARs rather than trusting
  docs:
  - **Model hosting**: the Gemma models ADR-004 named (Gemma 3 1B/Gemma 2 2B) are
    gated on Hugging Face (login + license acceptance required, so no anonymous
    `downloadUrl` works) — baking a personal HF token into a public CI-built APK would
    let anyone extract and reuse it, so that path was rejected. Found a working
    ungated substitute instead: `litert-community/Qwen2.5-1.5B-Instruct`
    (`Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm`, ~1.5 GB, real
    SHA-256 verified via HTTP HEAD's `x-linked-etag`). ADR-004 is updated for both
    the runtime and the model swap (done, same PR as the real `LocalLlmProvider` -
    see Completed below), including a filename rename dropping "mediapipe".
  - **Toolchain (resolved in #63)**: every published `litertlm-android` version
    (checked 0.9.0 through 0.14.0, still current) is compiled with Kotlin metadata
    this project's old `kotlin = "2.0.0"` couldn't read, which cascaded into needing
    a Gradle 8→9 + AGP 8→9 + Kotlin 2.0→2.3+ + KSP toolchain migration first. A prior
    run reverted this after `services.gradle.org` 403'd fetching the Gradle 9
    distribution from its sandbox; retried in #63 and the 403 turned out to be
    transient (200 on retry), so the full bump landed: Gradle 9.6.1, AGP 9.3.0,
    Kotlin 2.3.10, KSP 2.3.10 (KSP dropped its version-plus-suffix scheme as of
    2.3.0 — the KSP version now matches Kotlin's directly), Hilt 2.60.1 (2.51.1 has
    a documented KSP2/Kotlin-2.3 incompatibility), Room 2.8.4. AGP 9 also turns on
    built-in Kotlin and a new non-generic DSL by default, both incompatible with the
    `org.jetbrains.kotlin.android` plugin every `petu.*` convention plugin applies —
    `gradle.properties` now sets `android.builtInKotlin=false`/`android.newDsl=false`
    to opt out rather than take on the built-in-Kotlin migration as a separate,
    unrelated side quest (AGP 10.0 removes this opt-out — revisit then).
    `AndroidCommon.kt` needed one real fix: `CommonExtension` lost its generic type
    parameters in AGP 9's DSL. CI-confirmed green (`lintDebug`+`testDebugUnitTest`,
    real compilation against the real Android SDK). `litertlm-android` itself,
    `ModelManager`, and a real `LocalLlmProvider` are still not written — that's the
    next slice.
  - P9c (investments) depends on P8 and stays paused. P9b (ingestion/categorization)
    turned out to be only *partly* blocked on P8, the same way P9a wasn't blocked at
    all: the deterministic parsing/categorization core (regex template bank +
    merchant-rule dictionary) doesn't touch `:core:ai`, so it landed on `main` via #66
    without waiting on P8 or the bug below. `finance.categorize` (the LLM
    categorization fallback for an unseen merchant) is now also wired up, on
    `claude/finance-sms-transactions-mcy7b5` (see the P9 entry in "Remaining" below) —
    `finance.extract_title` (LLM-based title extraction, run once per ingested
    transaction alongside the regex parser rather than as its fallback) is also now
    wired up, on the same branch. That's narrower than `LlmExtractor`'s originally
    envisioned full amount/direction/merchant/accountTail extraction, which remains
    unbuilt - those three fields still come exclusively from the deterministic
    template parser.
  - **Found while scoping P9b's LLM step, fixed**: `LlmService.execute()`'s
    fallback-on-`LocalModelUnavailable` path (for a `LOCAL_FIRST`+`sensitiveData`
    task) called `LlmRouter.onlineFallback()`, which had no `financeOnlineLlmAllowed`
    check at all — so a local-inference failure would have silently reached a cloud
    provider by default regardless of the privacy toggle, for any such task. Fixed by
    routing the fallback candidate through the same sensitivity/privacy check
    `resolve()` already applies to its own candidate (`onlineFallback` now takes the
    task); `finance.categorize` is the first task to actually exercise this path.

**Autonomous run in progress** (user-authorized): merging on CI-green without the
on-device-test gate, and moving phase-to-phase without pausing for confirmation, per
the exception noted in `AGENTS.md`'s "Working the roadmap" section. Anything that
would normally block on a human on-device pass is still called out here and in each
PR description — it's just not blocking the merge during this run.

## Completed

| # | What | PR(s) |
|---|---|---|
| — | Architecture planning docs (`00-overview.md` … `05-roadmap.md`, ADRs, feature specs) | #6 |
| P0 | Build foundations: `build-logic/` convention plugins, version catalog, CI (lint/test/assembleDebug) | #7 |
| P1 | Core extraction: `:core:common` (`AppResult`/`AppError`, dispatchers), `:core:designsystem` (`PetuTheme`), `:core:ui` (`PetuViewModel` MVI base) | #8 |
| — | CI: downloadable debug APK published on every merge to main | #9 |
| — | Dashboard + first pass of the shared design system, from the Figma-exported design | #10 |
| — | CI: preview APKs on PR pushes, stable debug signing key (in-place updates), PR screenshot rendering (screenshot part later reverted — see below) | #11 |
| P2 | Infra cores: `:core:network` (Ktor factory), `:core:datastore` (DataStoreFactory), `:core:security` (KeyVault), `:core:database` (Room builder helper) | #12 |
| P3.1 | `:core:ai` module skeleton: provider SPI (Gemini/OpenAI/Anthropic/OpenAI-compat/Local), `ModelCatalog`, `LlmRouter`/`LlmService` — additive, unused by app | #13 |
| P3.2 | Nutrition cut over to `LlmService`; deleted `AnalyzerFactory` and the old per-provider analyzer classes; fixed the model-id-mismatch bug; added Settings → AI Provider Keys screen | #14 |
| — | UI redesign: Bento-style dashboard/screens applied app-wide (design-system components: `PetuTopBar`, `PetuListRow`, `PetuOutlineCard`, etc.) | #15 |
| P4.1 | `:core:miniapp` contract module (`MiniApp`, `MiniAppManifest`, `MiniAppRegistry`) — additive, unused by app | #16 |
| P4.2 | Type-safe navigation (ADR-007): `@Serializable` routes replacing `ScreenRoutes.kt` string routes + URL-encoded-JSON args | #17 |
| P4.3 | `NutritionMiniApp` wired through the contract; dashboard/settings hub become registry-driven for nutrition (Finance/Todo/Notes stay as static shell placeholders — not real MiniApps yet) | #18 |
| — | Docs: `PROGRESS.md` tracker + `AGENTS.md` conventions (this file and its root/docs siblings) | #19 |
| P4.4 | Fitbit extraction into `:core:integrations:fitbit`: feature-agnostic API (`FitbitFoodLogEntry`), switched OAuth to Authorization Code + PKCE (dropped client secret), fixed `SavedMealsViewModel`'s bypass-and-lost-id bug, `lifecycleScope` for startup token refresh | #20 |
| P4.5 | Physical module move: nutrition's domain/data/ui code relocated from `:app` into `:feature:nutrition` (`AutoBackupService`/`AppBackup`/`ExportImport*` moved along with it — see PR description for why); `:app` is now shell-only per `00-overview.md`'s module table | #22 |
| — | Docs: P4 wrap-up, `AGENTS.md` conventions (docs+code together, keep pushing to an open phase PR, proactively note standing preferences here) | #23 |
| P5.1 | `:core:backup` contract + engine: `BackupContributor`/`BackupWriteContext`/`BackupReadContext`/`LegacyV1BackupImporter` added to `:core:miniapp` (see the note in `01-mini-app-contract.md` for why not `:core:backup`), plus `MiniApp.backupContributor`. New `:core:backup` module holds `BackupEngine` (zip export/import, legacy-v1 bare-JSON auto-detection, per-domain file-path scoping) | #23 |
| P5.2 | `NutritionBackupContributor`: covers meals, saved meals (new — v1 never had these), meal images (new), and profile prefs (new); recognizes legacy v1 `AppBackup` JSON via `LegacyV1BackupImporter`. Added `MealLogger.replaceAllSavedMeals`/`SavedMealDao.replaceAll` (saved meals never had bulk-replace before). Wired as `NutritionMiniApp.backupContributor`. Still not called from anywhere — `BackupEngine` has no caller yet (that's P5.3) | #24 |
| — | CI speedup: `lintDebug`+`testDebugUnitTest` combined into one `./gradlew` invocation that runs on every push; `assembleDebug` (+ the GitHub Release publish) now only runs on push to `main`, not on every PR push — nothing installs a PR-only debug build, so no reason to pay the packaging cost until merge; `org.gradle.parallel`/`org.gradle.caching` turned on (previously off/commented out). The "Lint" step alone was 4m26s of a ~5m50s total run — see PR for the before/after | #25 |
| P5.3 | Wired `BackupEngine` into the shell: Settings > Backup & Restore screen (zip export/import, `.zip`/SAF document picker), `ShellBackupContributor` (theme + AI-model settings, picks up legacy v1's `userModelSelection`), `BackupContributorRegistry` (Hilt multibinding gathering every MiniApp's contributor plus the shell's own), WorkManager-backed `AutoBackupScheduler`/`AutoBackupWorker` replacing the old fire-and-forget `triggerAutoBackup()` calls, `AutoBackupPreferences` (`:core:backup`-owned, same physical DataStore keys as before — "don't move bytes, move access"). Deleted the old ad hoc `AutoBackupService`/`AppBackup`/`ExportImportScreen`/`ExportImportViewModel`, and the now-dead `selectedModelId`/auto-backup fields on nutrition's `UserPreferencesRepository`. **Not yet confirmed on-device** (merged without a device pass — see "In progress" below). | #26 |
| — | Docs: `LEARNINGS.md` (SDLC/workflow-improvement changelog, distinct from this tracker and `AGENTS.md`), plus an `AGENTS.md` instruction to keep it updated automatically going forward | #27 |
| P6.1 | `:core:miniapp` contract additions: `WorkerRegistration`/`PermissionSpec`/`SpecialAccess`/`ChannelSpec` + `MiniApp.workers`/`requiredPermissions`/`notificationChannels` — additive, unused by app (mirrors P4.1/P5.1's pattern; the doc in `01-mini-app-contract.md` already specified this shape, no deviation) | #28 |
| P6.2 | New `:feature:todo` module (data layer only, no UI yet): `TaskList`/`Task` entities, `Priority` enum, `Recurrence` sealed class (Daily/Weekly/Monthly/Yearly RRULE subset, with materialize-on-complete `nextOccurrenceAfter`), Room `TodoDatabase`/DAOs/converters, `TodoRepository` + Room impl, Hilt wiring. `:core:common`/`:core:designsystem`/`:core:miniapp` deliberately not added yet — nothing in this slice uses them | #29 |
| P6.3 | Todo reminders: `ReminderScheduler` (exact `AlarmManager.setExactAndAllowWhileIdle` when available, else an inexact WorkManager one-shot — one interface, callers don't know which), `ReminderResync` (recomputes the single next-upcoming reminder across all tasks and (re)arms the scheduler), `TodoReminderReceiver` (`@AndroidEntryPoint`, handles the exact-alarm fire plus notification Done/Snooze-1h actions), `TodoReminderFireWorker`/`TodoReminderSyncWorker` (`@HiltWorker`), `todo.reminders` notification channel. Still not wired to a `MiniApp` — no `TodoMiniApp` exists yet, so nothing actually schedules the periodic sync worker or registers the channel; that's P6.4/P6.5 | #30 |
| P6.4 | Shell `MiniAppInitializer`: reads every registered `MiniApp`'s `notificationChannels`/`workers` at startup and acts on them (`NotificationManager.createNotificationChannel`, `WorkManager.enqueueUniquePeriodicWork`) — the shell-side consumer of P6.1's contract fields, general plumbing, not todo-specific. Called from `App.onCreate()` (`App` didn't override `onCreate()` before; now field-injects `MiniAppInitializer` the same way it already does `HiltWorkerFactory`). Verified harmless with today's empty `MiniApp` set — `NutritionMiniApp` populates neither field, so this is a no-op until `TodoMiniApp` exists (P6.5) | #31 |
| P6.5 | `TodoMiniApp` (full `MiniApp` impl: manifest, `workers` = `todo.reminder-sync` every 30min, `requiredPermissions` = `POST_NOTIFICATIONS` + `SCHEDULE_EXACT_ALARM`, `notificationChannels` = `todo.reminders`, `backupContributor` still null) + one screen: Todo home ("Today" view — overdue/due-today/no-date grouped, quick-add, list switcher chips), `TodoHomeViewModel` (`PetuViewModel`, bootstraps a default "My Tasks" list on first launch), `TodoDashboardCard`/`TodoDashboardViewModel`. Wired the shell's dashboard card slot and the Apps-grid/dashboard "Todo" tiles to the real `TodoMiniApp` (mirrors exactly how Nutrition's slot already worked — `AppNavHost.kt`/`DashboardScreen.kt`/`AppsScreen.kt` touched, same one-time wiring nutrition needed in #18, not a violation of "new mini-apps touch zero shell files"). Deleted the static placeholder `TodoBentoCard`. This is where P6.1/P6.3/P6.4 actually get consumed for the first time. List view and Task editor screens are separate follow-up slices (P6.6+), not attempted here. **Needs an on-device pass**: first real UI + live WorkManager worker registration + permission declarations landing together — none of this (reminders actually firing, exact-alarm vs inexact fallback, notification channel appearing in system settings) can be verified by CI | #32 |
| P6.6 | Todo list view: `TodoListScreen`/`TodoListViewModel` show one list's open tasks (complete-toggle, same row style as home). No reorder — `Task` has no `order` field and the spec's "reorder" mention isn't worth a speculative schema addition for a screen that's still this early; revisit if it's actually needed. New `TodoListRoute(listId)`; Todo home's list-switcher chips get a "View full list" button that navigates there. Task editor screen (create/edit with due date/time, priority, recurrence, reminder offset) turned out big enough (date/time pickers, a 4-variant recurrence picker) to warrant its own PR rather than bundling both screens here — split per judgment call, not attempted in this PR | #33 |
| P6.7 | Task editor: `TodoEditorScreen`/`TodoEditorViewModel`, one screen for both create and edit (`TodoEditorRoute(taskId: Long? = null)` — null means create). Title/notes, list picker, due date+time (`DatePicker`/`DatePickerDialog` mirrors the existing pattern in `feature/nutrition/.../AnalysisScreen.kt`; there was no `TimePicker` precedent anywhere in the app, so a minimal `TimePicker`-in-`AlertDialog` wrapper was built the same way), priority (`FilterChip` row over the 4 `Priority` values), recurrence (type chips + the minimal per-variant fields — weekly day toggles, monthly day-of-month; deliberately no interval UI, keeping v1 to "every N" = 1), reminder offset (a handful of common presets, not every possible lead time). Delete lives on the ViewModel (`onDeleteClicked`), reusing the same `NavigateBack` effect as save, rather than routing it through `TodoMiniApp` — it already has `TodoRepository` injected, no reason to plumb it further out. Wired: `TodoHomeScreen`/`TodoListScreen` task rows are now tappable (`PetuListRow.onClick`) and both screens gained a "New task" button in their top bar. **Needs an on-device pass**: same reasons as #32, plus this is the first screen combining both date and time pickers and the full recurrence/reminder field set | #34 |
| P6.8 | `TodoBackupContributor` (domain `todo`, version 1, no `LegacyV1BackupImporter` — todo never existed pre-v2): exports/imports `TaskList`+`Task` as one JSON payload. Added `@Serializable` directly to the `Task`/`TaskList` Room entities (mirrors nutrition's `LoggedMeal` pattern of one class serving both Room and kotlinx.serialization), plus a small `InstantSerializer` (epoch millis) since `java.time.Instant` has no built-in `KSerializer` — same reasoning as P6.2's `DayOfWeekSerializer`. Added unfiltered `getAll`/`replaceAll` to both DAOs (backup needs archived lists and completed tasks too, not just the active/open queries the UI uses) and matching `TodoRepository` snapshot/replace methods. Wired as `TodoMiniApp.backupContributor` (was `null`). Picked up automatically by `BackupContributorRegistry` — no shell wiring needed, same as nutrition's contributor. **P6 (`:feature:todo`) is now code-complete.** Needs an on-device backup export → wipe → import round-trip pass, same as P5's flag below | #35 |
| P7.1 | New `:feature:notes` module (data layer only, no UI yet): `Note` entity, `NoteFts` (Room FTS4 `contentEntity = Note::class`, auto-synced via SQLite triggers — matches `00-overview.md#retired-mini-apps-2026-10-07`'s schema exactly), `NotesDatabase`/`NoteDao` (active/archived/search/pin/archive queries, plus unfiltered `getAll`/`replaceAll` for the eventual backup contributor), `NotesRepository` + Room impl (`search()` turns raw text into an ANDed FTS4 prefix query, e.g. `"foo bar"` → `"foo* bar*"`), Hilt wiring. `:core:common`/`:core:designsystem`/`:core:ui`/`:core:miniapp` and kotlinx.serialization deliberately not added yet — nothing in this slice uses them (mirrors P6.2's exact reasoning; `Note` has no nested type needing JSON storage the way `Recurrence` did, so serialization waits for the backup slice) | #36 |
| P7.2 | `NotesMiniApp` (manifest; no workers/permissions/notificationChannels — per the spec, Notes needs none; `backupContributor` still null) + Notes home screen (pinned section + reverse-chronological list, debounced FTS search field, FAB new-note) + Note editor/viewer screen in one slice, not split further like Todo's list/editor were — Notes' editor is a single markdown `TextField` (no date/time pickers, no recurrence), and the home screen's tap-to-open/FAB-new both fundamentally need a real editor route to land on, unlike Todo's home (which had inline quick-add and didn't need its editor until P6.7). Editor: view⇄edit toggle (autosave 800ms after the last keystroke, plus on exiting edit mode or navigating back - "no explicit save button" per spec), pin/archive/delete/share-as-text (`Intent.ACTION_SEND`), and a small in-house `MarkdownText` renderer (`ui/editor/MarkdownText.kt`) covering headings/bold/italic/bullet-and-checkbox lines/link-text-only (not clickable in v1) - not a general CommonMark parser, just the spec's stated subset. `NotesDashboardCard`/`NotesDashboardViewModel` (pinned-or-latest note's title + first line). `Note.displayTitle()`/`firstBodyLine()` extensions shared between the home list and the dashboard card so the "blank title falls back to first body line" rule lives in one place. Wired the shell: `AppNavHost.kt`/`DashboardScreen.kt`/`AppsScreen.kt` touched (registry.byId("notes"), onNavigateToNotes threaded through), replacing the static placeholder `NotesBentoCard`, same one-time wiring Nutrition (#18) and Todo (#32) needed. Archive screen and backup contributor are separate follow-up slices | #37 |
| P7.3 | Notes archive screen: `NotesArchiveScreen`/`NotesArchiveViewModel` show `NotesRepository.getArchivedNotes()` in the same `PetuOutlineCard`/`PetuListRow` list style as home, with a "Restore" `TextButton` per row (`setArchived(id, false)`) and tap-to-open (same editor route as home/search). New `NotesArchiveRoute`, reached via an archive `IconButton` added to Notes home's top-bar actions (no explicit nav trigger was specified beyond the screens table existing in the spec, so this was a judgment call). Also fixed a small UX gap noticed while wiring this: the editor's archive `IconButton` was always showing the "Archive" icon/label even when a note was already archived (opening a note from the new Archive screen would show "Archive" instead of "Unarchive") - now swaps to `Icons.Filled.Unarchive` when `isArchived` is true | #38 |
| P7.4 | `NotesBackupContributor` (domain `notes`, version 1, no `LegacyV1BackupImporter` — notes never existed pre-v2): exports/imports a single `notes: List<Note>` payload via the `getAllNotesSnapshot`/`replaceAllNotes` repository methods P7.1 already added for exactly this. Added `@Serializable` directly to `Note` (mirrors `Task`/`TaskList`'s P6.8 pattern) plus a small `InstantSerializer` (epoch millis, same reasoning as `:feature:todo`'s). kotlinx.serialization was already on the module's classpath since P7.2 (needed for the `@Serializable` route objects), so no build-file change was needed here. `NoteFts` isn't part of the payload — Room's content-entity triggers rebuild it automatically from the imported `Note` rows. Wired as `NotesMiniApp.backupContributor` (was `null`). **P7 (`:feature:notes`) is now code-complete.** Needs an on-device backup export → wipe → import round-trip pass, same as P5/P6's flags below | #39 |
| P11.1 | New `:feature:period` module (data layer only, no UI yet): `CycleEntry`/`SymptomLog` entities, `SymptomTag` enum (fixed 8-tag v1 vocabulary — cramps/headache/fatigue/bloating/mood swings/flow light-medium-heavy), Room `PeriodDatabase`/DAOs/converters (`LocalDate` stored as epoch-day `Long`), `PeriodRepository` + Room impl, Hilt wiring. `CycleCalculator` (`domain/model/CycleStats.kt`): pure, directly-testable cycle-stats math (current day-of-cycle, average cycle/period length, next-period estimate, on-period flag) kept separate from the repository, mirroring `Recurrence.nextOccurrenceAfter`'s separation in `:feature:todo` — `PeriodRepository.getCycleStats()` just maps `getAllCycleEntries()` through it, so stats recompute reactively whenever entries change. `:core:common`/`:core:designsystem`/`:core:ui`/`:core:miniapp` deliberately not added yet — nothing in this slice uses them (mirrors P6.2/P7.1's exact reasoning) | #40 |
| P11.2 | `PeriodMiniApp` (manifest — new `AppTints.Period` pastel-rose tint added to `:core:designsystem`, since unlike Finance/Notes, Period never had a static shell placeholder to inherit a tint from; no permissions/workers/notificationChannels per spec; `backupContributor` still null) + Period home screen: `MonthCalendar` (a small hand-built month grid — no calendar library exists anywhere in this codebase, and one grid-of-circles didn't warrant adding one, same call made for `:feature:notes`' `MarkdownText`; v1 is current-month-only, no swipe/multi-month), a cycle-day/next-period summary from `PeriodRepository.getCycleStats()`, and a log-today shortcut (start a cycle if none is open, end today's if one is). `PeriodDashboardCard`/`PeriodDashboardViewModel` (current cycle-day + next-period estimate, per spec). Wired the shell **for the first time** — `AppNavHost.kt`/`DashboardScreen.kt`/`AppsScreen.kt` touched, but unlike Nutrition/Todo/Notes there was no static placeholder tile/card to replace (Period was "noted for later" in the original Figma-based dashboard build, never got one), so this is a straight addition: a new full-width dashboard-card row (mirrors where Notes' card landed) and a new Apps-grid/dashboard "Period" tile. Cycle history, symptom log, and period settings screens are separate follow-up slices (P11.3), not attempted here | #41 |
| P11.3 | Cycle history + symptom log screens (`PeriodHistoryRoute`/`PeriodSymptomLogRoute`, reached via two new top-bar icon actions on Period home — mirrors how Notes' archive screen was reached via a `PetuTopBar` action in P7.3). `PeriodHistoryScreen`: `PetuOutlineCard`/`PetuListRow` list of past cycles (date range + computed length, or "ongoing"), delete per row. `SymptomLogScreen`: `DatePicker`/`DatePickerDialog` (mirrors the existing pattern in `feature/todo/.../TodoEditorScreen.kt`), a horizontally-scrollable `FilterChip` row over all 8 `SymptomTag` values (multi-select — a day can have more than one tag, each its own `SymptomLog` row; `SymptomTag.entries` doesn't fit one screen width unlike Todo/Notes' shorter chip rows, hence the scroll), and one shared optional note text field per day (propagated onto every currently-logged tag's row when explicitly saved — `SymptomLog.note` is per-row in the P11.1 schema, so "one note per day" is a UI-level convention over that shape, not a schema change; avoids a Room migration for a still-early v1 screen). **Deliberately deferred Period Settings (average cycle/period length overrides, reminder toggle) to its own later slice**, re-splitting the same way Todo's list/editor did in P6.6: the reminder toggle has no backing mechanism yet (v1's `requiredPermissions` is empty and the spec explicitly says the actual reminder scheduler is a later slice reusing Todo's `ReminderScheduler`, not a new one), and the overrides need a genuinely new small DataStore-backed preferences class (mirrors `AutoBackupPreferences`/nutrition's `UserPreferencesRepository`) — real new infra, not just a screen, so it's sized as its own slice rather than bundled in here | #42 |
| P11.4 | Period settings: `PeriodPreferences` (new, DataStore-backed via the existing `DataStoreFactory` helper, feature-owned like nutrition's `UserPreferencesRepository` rather than hoisted to a `:core` module) holds nullable cycle/period-length overrides. `PeriodRepository.getCycleStats()` now `combine()`s the raw `CycleCalculator.computeStats()` result with the two override flows and overlays them (an override replaces the computed average and `nextPeriodEstimate` is recalculated off the *effective* cycle length) — `CycleCalculator` itself stays pure/dependency-free and independently testable, the overlay lives in the repository layer only. `PeriodSettingsScreen`/`PeriodSettingsViewModel`: one numeric field per override (digit-filtered `OutlinedTextField` + Save/Clear), each showing the raw computed value as a hint so the override's effect is legible. Reached via a third top-bar icon on Period home (`Settings`, alongside `History`/`EditNote` from P11.3). **The reminder toggle from the spec's screen sketch is still not built** — no change from P11.3's reasoning, there's still no reminder mechanism to toggle. New `feature/period` deps: `:core:datastore` + `androidx.datastore.preferences` (first time this module has needed either). **P11's last remaining slice is now just the backup contributor (P11.5)** — which should fold `PeriodPreferences`' two override values into its payload alongside `CycleEntry`/`SymptomLog`, the same way `ShellBackupContributor`/`NutritionBackupContributor` cover settings, not just entities | #43 |
| P11.5 | `PeriodBackupContributor` (domain `period`, version 1, no `LegacyV1BackupImporter` — period never existed pre-v2): exports/imports `CycleEntry`+`SymptomLog` (via the `getAllCycleEntriesSnapshot`/`getAllSymptomLogsSnapshot`/`replaceAllCycleEntries`/`replaceAllSymptomLogs` repository methods P11.1 already added) plus the two length-override preferences from P11.4 (`repository.averageCycleLengthOverrideDays.first()`/`averagePeriodLengthOverrideDays.first()` for export, the matching setters for import) — covering settings alongside entities, same as `ShellBackupContributor`/`NutritionBackupContributor`. Added `@Serializable` directly to `CycleEntry`/`SymptomLog` (mirrors `Task`/`TaskList`/`Note`'s pattern from P6.8/P7.4) plus a small `LocalDateSerializer` (epoch-day, same conversion `PeriodConverters` already uses for Room) since `java.time.LocalDate` has no built-in `KSerializer` any more than `Instant` did. `SymptomTag` needed no custom serializer — it's a Kotlin-declared enum, unlike the JDK `java.time` types. kotlinx.serialization was already on the module's classpath since P11.2, so no build-file change was needed. Wired as `PeriodMiniApp.backupContributor` (was `null`). **P11 (`:feature:period`) is now fully code-complete (11.1–11.5) as of this PR** (P11.6 below adds to it later). Needs an on-device backup export → wipe → import round-trip pass, same as P5/P6/P7's flags below | #44 |
| P9a | `:feature:finance` ledger slice (ingestion/categorization is P9b, still blocked on P8): `Account`/`Txn` entities (fixed v1 category taxonomy per `04-feature-specs/finance.md`), Room `FinanceDatabase`/DAOs, `FinanceRepository`, Hilt wiring, `FinanceMiniApp` (manifest, dashboard card, no workers/permissions/notificationChannels), Finance home (net worth + month spend + category breakdown + recent transactions + inline account add/edit), transactions list (search + category filter), transaction editor (add/edit/delete), `FinanceBackupContributor`. Wired the shell — `AppNavHost.kt`/`DashboardScreen.kt`/`AppsScreen.kt` touched, replacing the long-hardcoded mock `FinanceBentoCard` (₹4.28L/+₹8,120 static numbers) with the real dashboard card. Built manual-entry-only and skipped ahead of P8 (unlike the roadmap's stated P9→P8 dependency) since nothing in this slice touches AI/local inference — that dependency only applies to P9b's LLM-based categorization | #46 |
| P11.6 | Period backfill + ovulation: `CycleCalculator` gained `projectFutureCycles`/`retrospectiveOvulations` (calendar-method ovulation — 14-day luteal phase before the next period start, fertile window = 5 days before through 1 day after ovulation; retrospective version reconstructs already-completed cycles from two real logged starts instead of guessing). `MonthCalendar` gained prev/next month paging and separate highlighting for actual/predicted period days, the ovulation day, and the fertile window (previously only current-month, single-predicted-day). `PeriodHistoryScreen` gained an "Add past cycle" dialog (start/end date pickers) and made existing rows tappable to edit, instead of only logging "today" and deleting | #47 |
| — | App-experience fixes: bottom Home/Apps/Settings nav bar changed from being manually re-declared per-screen (missing on Settings and every mini-app screen entirely) to a persistent shell `Scaffold(bottomBar = ...)` shown on every screen, with `navigationBarsPadding()` so it clears the system gesture/button nav bar on a real device instead of hiding behind it (root cause of the "sliver" report: it previously sat behind a `weight(1f)` spacer inside a non-scrolling `Column`, which silently clipped it once content exceeded the viewport). `FitbitConnectLauncher` no longer crashes when no browser resolves Custom Tabs (`ActivityNotFoundException` caught, falls back to a plain `ACTION_VIEW` intent, then a toast). Removed the debug-only AI-key auto-seed from `local.properties`, then — per a mid-session user direction change — removed the "AI Provider Keys" BYOK screen entirely: Gemini/OpenAI keys now come from `GEMINI_API_KEY`/`OPENAI_API_KEY` (`local.properties` locally, GitHub Actions secrets in CI) seeded unconditionally on every app start (`ApiKeyStore.seedFromBuild`); Claude/Anthropic hidden from the model picker (one filter line in `ModelSelectionScreen`) but `AnthropicProvider`/its DI binding untouched. Fitbit's three OAuth/API URLs moved out of `BuildConfig`/secrets into a `FitbitConfig` constants object — they're public, stable endpoints, not secrets, so `FITBIT_CLIENT_ID` is now the only Fitbit value CI needs to inject | #46, #47 |
| P10 (partial) | Room `exportSchema = true` everywhere: wired centrally in `petu.room`'s KSP config (`arg("room.schemaLocation", ...)`) rather than per-module, so every current and future Room database gets schema JSON committed under its own `schemas/` dir for free. Flipped all five `@Database(exportSchema = ...)` flags and verified the JSON actually generates for each module. While investigating this, found nutrition's `AppDatabase` entered this repo's entire history already at version 5 with `exportSchema = false` — meaning there's no schema-diff trail here to confirm whether `fallbackToDestructiveMigration = true` (still on for nutrition only) has ever actually been safe to fire, or would be safe to remove, for a real installed device. Left that flag alone rather than guess: flipping it blind trades a silent-data-loss risk for a hard launch crash if a real device is ever on a mismatched schema, which isn't obviously the better failure mode without evidence either way. `PetuDatabase.kt`'s doc comment and `05-roadmap.md`'s P10 scope note both explain why | #49 |
| — | Baseline unit test coverage: centralized `testImplementation(junit)` into both `petu.android.library` and `petu.android.application` convention plugins (`:app` needed its own copy — it's the one module on the application plugin, not the library one) so every module gets local unit tests for free. Added the project's first real test suites: `CycleCalculatorTest` (15 tests — ovulation estimate, fertile window, cycle projection, retrospective ovulation) and `RecurrenceTest` (13 tests — daily/weekly/monthly/yearly next-occurrence, including month-length clamping and leap-year edge cases) | #50 |
| — | App-experience fixes (user-reported, from an actual device build): Home tab could land on a stale restored screen instead of Dashboard — it previously shared the same `saveState`/`restoreState` navigation options as every other tab; now does a deterministic full-stack clear so it always shows a fresh Dashboard. Center "Apps" tab now tracks the most recently opened mini-app and re-enters it (restoring its back stack) instead of always showing the picker — falls back to the picker only if no mini-app has been opened yet this session — and its label shows that app's name. CI's "write local.properties from secrets" step always reported success even when a secret resolved to an empty string (root cause of a reported "No Gemini API key configured" build — most likely `GEMINI_API_KEY`/`OPENAI_API_KEY` were added somewhere other than this repo's Settings > Secrets and variables > Actions, e.g. an Environment or Codespaces secret store, which a plain `${{ secrets.X }}` reference can't see); CI now fails the build loudly, naming the missing secret, instead of silently shipping a broken APK | #50 |
| P10 (partial) | Release build config: `isMinifyEnabled = true` + `isShrinkResources = true` for the release build type, signed with the same committed debug keystore the debug variant already uses (no separate release identity exists yet — this app is sideloaded directly, not Play-published). Two `-dontwarn` rules added for Tink/slf4j's optional-dependency references (standard, well-known suppressions for `androidx.security.crypto`, not app-specific keep rules). Verified `:app:assembleRelease` succeeds. CI still only builds/publishes the debug variant, so this is dormant config — doesn't change what ships until CI is deliberately pointed at `assembleRelease`, which needs its own on-device pass first | #51 |
| P10 (partial) | CI additions from `05-roadmap.md`'s verification strategy: (1) `MiniAppRegistry` contract tests (`core/miniapp/src/test/.../MiniAppRegistryTest.kt`) — added blank-`id`/blank-`displayName` construction guards alongside the existing duplicate-id check, and tests for all three plus order-based sorting and `byId` lookup, using synthetic `MiniApp`s (the real Hilt-provided set is only visible from `:app`, which needs every feature module wired through DI — that's instrumented-test territory, not JVM-unit-testable, so out of scope here). (2) `BackupEngine` export→import round-trip test (`core/backup/src/test/.../BackupEngineRoundTripTest.kt`) — a fake `BackupContributor` round-trips a JSON field and a file through a real zip archive in memory; `BackupEngine`'s only Android-framework dependency is `Context.cacheDir` (used to stage an import's unzipped files), so mocking just that with `mockito-kotlin` (new test-only dependency, `:core:backup` only) keeps this a fast JVM test instead of needing Robolectric or an emulator | #52 |
| — | More per-module unit test coverage: `PkceGeneratorTest` (`:core:integrations:fitbit`) — includes RFC 7636 Appendix B's worked example as a known-answer test for the S256 code-challenge derivation; required swapping `PkceGenerator`'s `android.util.Base64` for `java.util.Base64`'s URL encoder first (byte-for-byte equivalent output, RFC 4648 URL-safe-no-pad both ways, but `android.util.Base64` throws on the JVM unit-test classpath — no Robolectric in this project), so this is now genuinely testable and has one fewer Android-framework dependency. `NoteTest` (`:feature:notes`) covers `displayTitle()`/`firstBodyLine()`'s fallback chain. `CurrencyFormatTest` (`:feature:finance`) covers `formatMinorAsRupees` — deliberately does *not* assert the exact digit-grouping pattern past 1 lakh, since that depends on which ICU/CLDR locale data the runtime bundles and differs between this desktop-JDK test and Android's own ICU implementation (flagged as an on-device verification gap, not something a JVM unit test can settle). `:core:ai` still has no test suite — good next target | #53 |
| — | `LlmRouterTest` (`:core:ai`): table tests for `LlmRouter.resolve`'s routing + privacy-gate decision logic — the exact "router/privacy-gate table tests" `05-roadmap.md`'s verification strategy names. Covers: non-sensitive tasks skip the privacy gate entirely; sensitive `DEFAULT` tasks fall back to local when online is disallowed; sensitive `ONLINE_ONLY` tasks fail closed (`BlockedByPrivacyPolicy`) rather than silently downgrading; `LOCAL_ONLY` bypasses the gate since its candidate is already local; a per-task override takes precedence over routing but still passes back through the privacy gate if sensitive; `onlineFallback()` never returns a `LOCAL` provider. `AiSettings` is DataStore-backed (real `Context` underneath) so it's mocked with `mockito-kotlin` (now also added to `:core:ai`, same pattern as `:core:backup`) rather than constructed for real — the router's own decision table is what's under test. This closes out the module unit-test sweep from the last two PRs: every module with meaningfully-testable pure logic (`:feature:period`, `:feature:todo`, `:feature:notes`, `:feature:finance`, `:core:integrations:fitbit`, `:core:miniapp`, `:core:backup`, `:core:ai`) now has a suite | #54 |
| P8 (toolchain) | Toolchain migration unblocking P8's local-LLM engine: Gradle 8.13→9.6.1, AGP 8.12.3→9.3.0, Kotlin 2.0.0→2.3.10, KSP→2.3.10, Hilt 2.51.1→2.60.1, Room 2.6.1→2.8.4 — `litertlm-android`'s AARs need Kotlin ≥2.3 metadata this project's old toolchain couldn't read (see "Skipped/paused" for the full chain of why). `gradle.properties` gained `android.builtInKotlin=false`/`android.newDsl=false` to keep the existing `kotlin-android`-plugin setup instead of AGP 9's new defaults; `AndroidCommon.kt` updated for `CommonExtension` losing its generic type parameters in AGP 9's DSL. CI-confirmed green (real compilation against the real SDK, not just this sandbox's config-phase-only check). No local-LLM code (dependency, `ModelManager`, real `LocalLlmProvider`) yet — purely the prerequisite, kept as its own PR so a failure would be easy to isolate | #63 |
| P8 | `LocalLlmProvider` real implementation (LiteRT-LM `Engine`/`Conversation`, lazily created and cached per loaded model, own single-thread dispatcher per ADR-004's risk mitigation) + `ModelManager` (`:core:ai`, WorkManager-backed download to `filesDir/models/<id>.litertlm`, `NetworkType.UNMETERED`-gated, SHA-256-verified via a new `ChecksumVerifier` with a known-answer unit test, `Flow<ModelDownloadState>` derived from `WorkInfo`) + `ModelDownloadWorker` (`@HiltWorker`, Ktor `onDownload` progress callback streamed to disk via `toInputStream()` to avoid buffering the ~1.5GB body). `ModelCatalog` swapped the placeholder Gemma entries for the real `litert-community/Qwen2.5-1.5B-Instruct` model (downloadUrl + SHA-256 pinned from an HTTP HEAD's `x-linked-etag`, per the prior session's investigation). `ModelSelectionScreen`'s existing "Local models (offline)" section gained per-model download/cancel/delete affordances and a progress subtitle instead of just a (previously non-functional) radio button — no new screen needed. ADR-004 and `03-shared-infra.md`'s Layer 2 section updated for the LiteRT-LM/Qwen2.5 swap (were still describing the original MediaPipe/Gemma decision); ADR-004 renamed to drop "mediapipe" from its filename. **Still open, deliberately not built here**: enum-label decoding and a JSON-repair retry (`03-shared-infra.md` flags both) — local structured output today is prompt-only, best-effort. **Unverified**: no sandbox here can download a 1.5GB model or run real on-device inference, so this is CI-verified for compilation only (`lintDebug`/`testDebugUnitTest`) — an actual airplane-mode smoke test (P8's roadmap exit criterion) needs a real device | #65 |
| P9b | `:feature:finance` SMS/notification transaction ingestion, the deterministic core (ADR-005): `NotificationListenerSource` (all builds) + `SmsInboxSource` (`petuFull` only, `READ_SMS`, full EPOCH-based history backfill) behind a new `play`/`petuFull` Gradle distribution-flavor split; relevance filter → regex template-bank parser → exact+fuzzy dedupe → merchant-rule categorization (contains-fallback) → create-or-match `Txn` / review queue; week/month rollup UI, review queue, Sources settings screen. Follow-up round (real device testing + a screenshot bug report): mini-app renamed to display as **"Spends"** (display-only); a one-time consent dialog now gates first-time notification/SMS capture; SMS scan (petuFull) actually requests `READ_SMS` at runtime (nothing did before) and immediately triggers a scan once granted instead of waiting up to 6h; `FinanceIngestWorker` survives a single source/message failing. Two unrelated `core/ai` bugs found and fixed while diagnosing a live nutrition report: `LlmRouter.resolve()` silently discarding a `LOCAL` global default for `RoutingPolicy.DEFAULT` tasks (all of nutrition's), and `AiNetworkModule`'s Json config never setting `encodeDefaults` so OpenAI/Anthropic/OpenAI-compat requests silently dropped default-valued-but-required fields (`type`/`name`/`strict`) — reproduced live as OpenAI's "Missing required parameter: 'text.format.type'" 400. **Not yet on-device-verified** (see "In progress" below) | #66 |
| P9b | Follow-up round 2: fixed the `core/ai` privacy-gate bug (`LlmRouter.onlineFallback` — see the P9b row above), then wired up `finance.categorize`, the LLM fallback tier `finance.md`'s §3 always called for. Merchant-rule dictionary first (exact match, then a contains-fallback), and only for a genuinely unseen merchant, one `finance.categorize` call (`LOCAL_FIRST`, `sensitiveData=true`), result cached as a new `CategoryRule(source=LLM)` so it's a one-time cost per merchant, not per transaction. Uses JSON-schema mode, not the enum-label mode `finance.md` describes (`LlmService` has no enum-label decoding path yet — still open, see the P8 row above). `Txn.categorySource` now actually reflects `RULE` vs `LLM` instead of always being hardcoded to `RULE`. Added the settings toggle for `financeOnlineLlmAllowed` (Sources → "AI categorization") that was missing entirely — without it, `finance.categorize`'s `LOCAL_FIRST` routing could never actually reach an online model, since the privacy toggle it needs had no UI anywhere to turn it on. **ADR-009: removed the `petuFull` flavor and `SmsInboxSource` entirely** — Petu is Play-only now, permanently, not a Play-default-with-sideload-alternative (prompted by Google Play Protect blocking the sideloaded APK on-device with an "increases risk of identity theft or financial fraud" warning, independent of Play Store review, plus the ongoing cost of maintaining two APKs). Removed: the `petu.distribution.flavors` convention plugin and flavor dimension, `SmsInboxSourceImpl`/its Hilt module/its manifest, `TransactionSource`/`TransactionSourceIds`/the `Set<TransactionSource>` multibinding (no implementation left to abstract over), `FinanceIngestWorker`/`FinanceIngestState` (nothing left to periodically backfill), the SMS-scan UI/consent copy, and CI's dual-flavor build/verify/release steps. `RawMessage`/`IngestPipeline` needed no structural change — already source-agnostic. See ADR-009 for the full consequences (no historical backfill on any build now, no catch-up if the listener is killed — live capture itself is unaffected) | #67 |
| — | Six small fixes after #67 (bottom-nav active-tab bug, the CI test break, two CI diagnostic steps removed, the KT-73255 warning, an emulator `SIGILL` crash guard for `LocalLlmProvider`) — see the "In progress" entries this replaces for the full writeup of each | #68, #69 |
| P9b | Removed the finance privacy gate and `LOCAL_FIRST` routing entirely (owner decision, prompted by the crash-guard investigation surfacing a routing surprise: selecting an online model + enabling "Allow online AI" didn't actually route `finance.categorize` there, since `LOCAL_FIRST` preferred a downloaded local model regardless). `finance.categorize` now uses plain `RoutingPolicy.DEFAULT`, tried exactly once against whichever model is selected in Settings > AI Models — no local-first preference, no cross-provider retry on failure, for any task. Removed: `RoutingPolicy.LOCAL_FIRST`, `LlmTask.sensitiveData`, `LlmRouter.onlineFallback()`, `AppError.Llm.BlockedByPrivacyPolicy`, `AiSettings.financeOnlineLlmAllowed` (DataStore key + `ShellBackupContributor` field), and Finance Sources' "Allow online AI" toggle UI — consent dialog copy now points at Settings > AI Models as the actual online-vs-local control. `LlmRouter.resolve()` returns a plain `ModelInfo` (can't fail any more); `LlmService.execute()` is a single resolve-then-call. ADR-003 gained a dated update section (original Decision/Consequences kept as historical record); `03-shared-infra.md`/`05-roadmap.md`/`00-overview.md`/`finance.md` updated to match | #69 |
| P8 | Three real-device bugs fixed, reported right after #65/#74's on-device confirmation: (1) **download died and restarted from 0% on leaving the screen/app** - `ModelDownloadWorker` ran as a plain `CoroutineWorker`, subject to WorkManager's ~10-minute background-execution limit, with no partial-resume support; now calls `setForeground()` for the whole download (`ForegroundInfo` + `FOREGROUND_SERVICE_TYPE_DATA_SYNC`, a low-importance progress notification), which needed `core/ai`'s first `AndroidManifest.xml` (`FOREGROUND_SERVICE_DATA_SYNC` permission + a `tools:node="merge"` override giving WorkManager's `SystemForegroundService` the `dataSync` type). (2) **Wi-Fi-only removed** (owner request): `NetworkType.UNMETERED` → `NetworkType.CONNECTED`, "Wi-Fi only" dropped from `ModelSelectionScreen`'s subtitle text - the app doesn't get to decide cellular data isn't worth it. (3) **Delete had no confirmation and didn't update the UI**: `LocalModelRow` now shows an `AlertDialog` before calling `onDelete()`; `ModelManager.downloadState()`'s `Flow` only re-emitted on WorkManager `WorkInfo` changes, and a plain file delete doesn't touch WorkManager at all, so the row stayed stuck showing "Downloaded" - `delete()` now bumps an internal `MutableStateFlow` counter `combine()`d into the flow to force a recompute. ADR-004 gained a 2026-07-26 update section for all three | #75 |
| P8 | Local model catalog expanded from one entry to four, per explicit user request. Re-checked Gemma at every size down to the 270M variant (`litert-community/gemma-3-270m-it`) - every one reports `gated: "auto"` via the HF API, same blocker the original Qwen2.5 swap found for Gemma 3 1B/Gemma 2 2B, now confirmed to extend to every Gemma size; Gemma stays unavailable here. Added three more confirmed-ungated `litert-community` models instead (checked via the HF API's `gated` field, and confirmed each actually ships a `.litertlm` file - one candidate, `Qwen2.5-0.5B-Instruct`, was ungated but only had the older MediaPipe `.task`/`.tflite` formats and was rejected for that): **Qwen3 0.6B** (`local-qwen3-0.6b`, mixed int4, ~475 MB, fastest/smallest), **LFM2.5 1.2B Thinking** (`local-lfm2.5-1.2b-thinking`, int4, ~700 MB, reasoning-tuned middle ground), **SmolLM3 3B** (`local-smollm3-3b`, q4, ~1.9 GB, highest-quality option, filling Gemma 2 2B's originally-intended role). No structural changes needed - `ModelManager`/`ModelDownloadWorker` were already keyed by model id, `ModelSelectionScreen`'s "Local models (offline)" section already iterated the full catalog. Found and fixed one real gap the second local entry surfaced: `LlmRouter.localModel()` (the `LOCAL_ONLY` fallback, unused by any shipped task today but real logic) picked the first `ProviderId.LOCAL` catalog entry unconditionally regardless of download status - now injects `ModelManager` and prefers an actually-downloaded local model, falling back to the first entry only if none are downloaded yet. ADR-004/`03-shared-infra.md` updated to match | #78 |

**P4 is done.** Confirmed on-device: Fitbit connect/log works post-PKCE-switch (#20's device-test flag cleared); the earlier "crash on Connect to Fitbit" report turned out to be an IDE/emulator debugger-attach hang, not a code bug.

**Dropped/reverted along the way:**
- Compose Preview screenshot-in-CI (part of #11's follow-up) — the `com.android.compose.screenshot` plugin (alpha) never produced output against pinned AGP; reverted, kept the preview-APK infra.
- React Native migration path (PRs #1–4, `docs/migration/`) — explored and shelved; this project is native Kotlin/Compose (locked decision #1 in `00-overview.md`).

## In progress

- **On-device verification owed for P5, P6, P7, and P11**: none of these phases' device-only behavior has been confirmed on a real device yet (this run merged on CI-green without that gate — see the banner above). Needs a pass covering:
  - P5 (Backup v2): WorkManager auto-backup actually fires and writes to the chosen SAF folder, the folder picker/override toggle behave correctly, and a manual export → wipe → import round-trip restores equivalent state (nutrition data, saved meals + images, theme, AI settings).
  - P6 (`:feature:todo`, #32/#34/#35): reminders actually firing (exact-alarm vs inexact WorkManager fallback), the `todo.reminders` notification channel appearing in system settings, date/time/recurrence save-reload round-trip in the editor, and the todo domain surviving a backup export → wipe → import round-trip.
  - P7 (`:feature:notes`, #37/#38/#39): FTS4 search actually returning correct results on-device (Room's FTS trigger sync and query plan can't be verified by CI's unit-test-only run), autosave firing at the right moments, the share-as-text `Intent.ACTION_SEND` chooser working, archive/restore round-tripping correctly, and the notes domain surviving a backup export → wipe → import round-trip (including the FTS index rebuilding correctly on import).
  - P11 (`:feature:period`, #41/#42/#43/#44): the month calendar rendering correctly (day-of-week alignment, period-day shading, predicted-day marker), the log-today shortcut behaving correctly across day boundaries, the symptom log's date picker/multi-tag chip row/shared-note UX actually feeling usable on a real screen, length overrides persisting across app restarts and correctly overriding the cycle-day/next-period estimate, and the period domain (entries, logs, overrides) surviving a backup export → wipe → import round-trip.
  - P9a (`:feature:finance`, #46) and P11.6 (period backfill/ovulation, #47), plus the app-experience fixes bundle (#46, #47, #50): the persistent bottom-nav shell and Fitbit-crash fallback specifically need a real-device pass — both were reported broken on-device (nav bar clipped behind the system bar; Fitbit connect crashing) by CI-green-but-unverified merges, so a repeat of the same failure mode here is the specific risk to check for, not just "does it build." #50's Home-tab/center-tab nav rewrite and the new CI secrets check are also unverified on-device yet — they were written to fix two more device-reported bugs (Home not reliably landing on Dashboard; Gemini key missing at runtime) but this sandbox has no device/emulator to confirm the fix against the original repro.
  Once confirmed, fold the result into this file the same way P4's device-test confirmation was recorded above.

- **P9b, on-device pass owed for #66 through #69** (see the P9b Completed rows above): `NotificationListenerService` capturing a real bank/UPI notification, the consent dialog's copy/flow actually making sense on a real screen, a backup export → wipe → import round-trip covering the new entities, `finance.categorize` actually calling the selected model and producing a sensible category, and confirming the single-flavor build (post-`petuFull`-removal) still installs and works end to end. (The `SmsInboxSource`/`READ_SMS`/`play`-manifest items previously listed here are moot - see ADR-009 below, that capability no longer exists on any build.)

- **On `claude/finance-sms-transactions-mcy7b5`, not yet in a PR** - a round of fixes from the owner's first real on-device test of #69's build (screenshots + Logcat):
  1. **Merchant was showing as the capturing app's package name** (e.g. `com.google.android.apps.messaging`) instead of the actual parsed merchant: `TemplateParser`'s old fallback, `merchantRaw ?: message.sender`, made sense when `sender` meant a bank's SMS shortcode (pre-ADR-009) but became nonsensical once `sender` started meaning "the notification's source package" - the fallback was never updated for that shift. `ParsedTxn.merchantRaw` is now nullable instead of ever being backfilled with `sender`; the notification-source package name gets its own field instead (item 2).
  2. **New `Txn.sourceApp` field** (`FinanceDatabase` v2→v3, `MIGRATION_2_3`): `NotificationListenerServiceImpl` now resolves the posting app's real launcher label via `PackageManager` (so a newly-allowlisted package needs no manual name mapping) - "SMS" specifically for whichever app is the current default SMS handler, the real app label ("Google Pay", "PhonePe", ...) for everything else. Threaded through as `RawMessage.sourceLabel` → `Txn.sourceApp`, shown as `Txn`'s badge (`TxnSourceBadge.kt`'s new `displayBadge`) in place of the old three-value `TxnSource` badge alone.
  3. **Partial transactions instead of nothing, when a message doesn't fully match a template**: `TemplateParser.parse()` previously required a full template match before extracting *anything*; now only an amount is mandatory - direction falls back to a generic debit/credit keyword guess and merchant tries all three prepositions generically when the template's own preposition (or no template at all) comes up empty, rather than failing the whole parse. New `Txn.needsReview` flag (same migration) marks anything that used a fallback path; `IngestPipeline` skips the LLM categorize call when merchant is null (nothing to categorize) rather than sending it an empty string. The editor screen shows a banner on a flagged txn and clears the flag on save - fixing it *is* the review. Surfaced (and fixed) an adjacent latent bug found while wiring this up: `FinanceTxnEditorViewModel.onSave()` never carried `source`/`sourceApp`/`categorySource`/`merchantNormalized` through from the loaded txn, so editing *any* field of an auto-captured transaction silently reset it to look like a fresh manual entry - exactly the flow this feature depends on working correctly.
  4. **Category is now a searchable dropdown** (`ExposedDropdownMenuBox`, type-to-filter) in the transaction editor, replacing a horizontally-scrolling chip row that only showed a few of the 18 categories at a time with no indication more existed off-screen.
  5. **Recent Transactions rows on Spends home are now clickable** (`FinanceHomeScreen`'s `TxnRow` gained an `onClick`, wired to the same `FinanceTxnEditorRoute(txnId)` the Transactions list already used) - previously only reachable via "View all" first.
  6. **Notification capture appeared to stop after ~2 notifications**: likely cause is Android's own notification-grouping behavior - a messaging app bundles multiple notifications from the same sender into one summary after the first couple, and the summary's `EXTRA_TEXT` is often generic ("2 new messages") while the real content moves to `EXTRA_TEXT_LINES`/`EXTRA_BIG_TEXT` instead, so reading only `EXTRA_TEXT` silently stopped finding transactional content in later notifications from the same sender. `NotificationListenerServiceImpl.extractBody()` now reads all three, preferring the richest available. Also wrapped `pipeline.process()` in a try/catch (logs, doesn't rethrow) so one bad message can't have any chance of affecting the next, even though `SupervisorJob` already isolates failures per-launch. Not independently on-device-confirmed as *the* root cause - flagged for the owner's retest.
  7. **Removed the Net Worth section** from both the Spends dashboard card and the Spends mini-app's own home screen (`FinanceDashboardCard`/`FinanceHomeScreen` + their ViewModels).

  New `IngestPipelineTest`/`TemplateParserTest` cases cover the partial-parse/needsReview/sourceApp paths. The v2→v3 migration is a plain two-column `ALTER TABLE ADD COLUMN` (same shape as v1→v2) - not separately on-device migration-tested (no `MigrationTestHelper` precedent in this repo, per the v1→v2 note); flagged for the owner's install-and-inspect pass alongside everything else in this bullet.

- Separately diagnosed (no code change): Nutrition's "Describe Your Meal" failing with `Error: LocalModelUnavailable` on the emulator with Qwen2.5 selected and shown "Downloaded" is the crash guard above (`LocalLlmProvider.generate()`'s `isLikelyEmulator()` check) working exactly as designed, not a new bug - every task routed to the local provider, not just `finance.categorize`, hits the same guard, since local inference is genuinely unable to run on this emulator (confirmed by the earlier `SIGILL`). Needs a real device to exercise local-model paths at all. **Confirmed on a real Android phone (owner, 2026-07-26): local inference actually works end-to-end** - Qwen2.5 1.5B downloaded via Settings > AI Models, selected as the active model, `nutrition.analyze_text` ("Describe Your Meal") ran against it and returned a real result. First real-device confirmation that `LocalLlmProvider`'s `Engine`/`Conversation` lifecycle (P8, #63/#65) works outside CI's compile-only check - the emulator-only guard is doing exactly what it was meant to.

- **On `claude/finance-sms-transactions-mcy7b5`, not yet in a PR** - three more small UI fixes from continued on-device testing:
  1. **Removed the Week/Month toggle on Spends home entirely** (owner decision, after the "Month" `FilterChip` was wrapping onto two lines - the label + two chips were all unweighted children of one `SpaceBetween` row with no margin to spare) - simpler to just always show the month, per the owner's call, than to fix the squeeze. `FinanceHomeViewModel`'s `Period` enum/state and `onPeriodSelected` are gone; `FinanceHomeUiState.periodSpendMinor` is now `monthSpendMinor`, unconditionally month-ranged.
  2. **`DailyAnalysisScreen`** (nutrition's daily log) had a real, concrete redundant-padding bug: a nested `Scaffold` with its own `floatingActionButton`, whose `LazyColumn` *also* manually reserved `bottom = 80.dp` "Space for the FAB" - on top of the clearance `Scaffold`'s own `padding` already computes for a placed FAB automatically. Reduced to `16.dp` (Scaffold's automatic FAB-aware padding does the rest).
  3. **Both `DailyAnalysisScreen` and `AnalysisScreen`** (meal detail/edit) gained `contentWindowInsets = WindowInsets(0, 0, 0, 0)` on their `Scaffold`s - every mini-app screen nests its own `Scaffold` inside the shell's (which is already `navigationBarsPadding()`-aware for its persistent bottom bar), so a nested `Scaffold`'s default system-bar inset reservation double-counts space the shell already cleared. `AnalysisScreen`'s fix is the less certain of the two (no equally obvious smoking-gun value like `DailyAnalysisScreen`'s 80dp) - flagged for the owner's retest specifically.

- **On `claude/finance-sms-transactions-mcy7b5`, not yet in a PR** - AI title extraction, automatic accounts, and a transaction-row redesign (owner decision, prompted directly by an on-device screenshot showing "hdfc account 1234" as a transaction's title for a salary credit with no real merchant):
  1. **`finance.extract_title`**, a new LLM task (`FinanceTasks.kt`) plus `FinanceTitleExtractor`/`LlmFinanceTitleExtractor` (mirrors `FinanceCategorizer`/`LlmFinanceCategorizer` exactly, same `RoutingPolicy.DEFAULT`/try-once/no-cross-provider-fallback policy) - called once per ingested transaction (not cached per merchant the way `finance.categorize` is, since a title's phrasing is message-specific, not merchant-stable) with the full message body plus the regex-guessed merchant as a hint. Its output becomes `Txn.merchant` (the display title); a failure falls back to the old regex guess unchanged. `merchantNormalized` (the `CategoryRule` dictionary key) is untouched - still derived from the regex merchant, not the AI title, so the existing per-merchant categorization cache doesn't fragment on titling variance.
  2. **Accounts now auto-create.** `IngestPipeline.resolveAccount()` replaces the old read-only `findAccountByTail` lookup: a parsed `accountTail` with no existing match creates a new `Account("Account •<tail>", BANK)` instead of leaving the transaction unassigned. Opportunistically writes a parsed balance figure onto the account too (on creation and on every later match) - the only remaining source of a non-zero balance now that manual entry is gone.
  3. **Manual account add/edit/delete UI removed** from `FinanceHomeScreen` (`AccountEditDialog`, the "Add account" row, tap-to-edit) - Accounts now renders as a plain read-only list (hidden entirely once empty). The transaction editor still lets a manual entry *pick* among existing accounts via its `FilterChip` row - that's selection, not creation, so it stays.
  4. **Transaction row redesign** (`FinanceHomeScreen`'s `TxnRow`, `FinanceTransactionsScreen`'s `TransactionRow`): headline is now the title, subtitle is `category · account name` (plus `· Needs review` when flagged), trailing is the signed amount - per the owner's explicit 4-field spec. Date and the per-source badge (`TxnSourceBadge.kt`'s `displayBadge`) are dropped from both rows to fit; `TxnSourceBadge.kt` deleted outright (no remaining callers - `Txn.sourceApp`/`TxnSource` themselves are untouched, so this is trivially re-addable if source visibility is wanted again later, e.g. in a detail view). `FinanceTransactionsViewModel` now also exposes `accounts` for the same name lookup. The txn editor's "Merchant" field is relabeled "Title" (display-only - the underlying state field and `Txn.merchant` column keep their names, no schema change).

  New `IngestPipelineTest` cases cover: AI title used when available, fallback to the regex guess on extractor failure, account auto-creation on no-tail-match, and balance seeding/updating from a parsed balance figure (both on account creation and on an existing match). No DB migration - both `Txn.merchant` and every `Account` field already existed; only what populates them and how they're presented changed.

- **On `claude/finance-sms-transactions-mcy7b5`, not yet in a PR** - an app-wide audit of the "content cut off / gapped near the bottom nav bar" bug class, prompted by a third on-device report (nutrition's Target Setting screen this time - the "Calculate & save targets" button was getting cut off). Rather than patch that one screen, audited every screen with its own nested `Scaffold` (~28 files) and found three distinct, previously-undiagnosed bug patterns, all now fixed consistently everywhere they occurred - the earlier two-screen `contentWindowInsets = WindowInsets(0,0,0,0)` fix (previous bullet's #2/#3) turned out to be a much smaller part of the real picture than it looked at the time:
  1. **`.padding(...).verticalScroll(...)` ordering (5 screens)**: `TargetSettingScreen`, `TodoEditorScreen`, `AiProviderKeysScreen`, `TextInputScreen` ("Describe Your Meal"), and `FinanceTxnEditorScreen` all chained `.verticalScroll()` *after* their padding calls on a plain `Column`, instead of before. Reordered to `.verticalScroll(state).padding(...)` throughout (matching `FinanceHomeScreen`'s already-correct pattern) so the padding is genuinely part of the scrollable content - guaranteeing breathing room below the last item regardless of viewport height - rather than just shrinking a fixed outer frame.
  2. **Missing scroll entirely (12 screens)**: `FinanceTransactionsScreen`, `PeriodHistoryScreen`, `NotesArchiveScreen`, `TodoListScreen`, `ReviewQueueScreen`, `FinanceSourcesScreen`, `SettingsScreen`, `BackupRestoreScreen`, `SymptomLogScreen`, `PeriodHomeScreen`, `PeriodSettingsScreen`, and `AppsScreen` all rendered a non-lazy `Column` (several with a `forEachIndexed`-over-`PetuOutlineCard` list, e.g. the full Transactions list and cycle/note/review-item lists) with no `verticalScroll` at all - fine while content was short, silently unreachable/overflowing once a list or settings section grew past one screen. Added `.verticalScroll(rememberScrollState())` (correct order per #1) to all twelve.
  3. **`LazyColumn`/`Box` sized `fillMaxSize()` instead of `weight(1f)` after sibling content (3 screens)**: `TodoHomeScreen`, `NotesHomeScreen`, and `SavedMealsScreen` each place their list (or empty-state placeholder) as a *later* child in a non-scrolling `Column` that already has a topbar/search-field sibling above it. A non-weighted `fillMaxSize()` child asks for the **full** column height regardless of what earlier siblings already consumed, instead of just the remaining space - pushing the list's own bottom content past the Column's actual bounds. Changed all three to `Modifier.weight(1f)`, matching the pattern `NutritionTargetsScreen`/`AnalysisScreen` already used correctly. (Screens where the topbar is itself a `LazyColumn` `item { }` rather than an outer sibling - `DailyAnalysisScreen`, `ModelSelectionScreen` - don't have this problem; `fillMaxSize()` is correct there and was left alone.)

  Net effect: every mini-app/settings screen in the app now follows one consistent, verified-correct shape for scrollable content. Not on-device-confirmed yet (this sandbox has no device/emulator) - flagged for the owner's retest, ideally across a few of the twenty touched screens rather than just the one originally reported.

- **On `claude/finance-sms-transactions-mcy7b5`, not yet in a PR** - fixed a "this month's spend" inconsistency between the Spends dashboard card and Spends home (owner-reported: dashboard showed ₹40, Spends home correctly showed ₹96 for the same three transactions). Root cause: both `FinanceHomeViewModel` and `FinanceDashboardViewModel` bounded their `getCategoryTotalsForRange` query with `Instant.now()` captured **once**, at `init {}` time, and reused for the query's entire (otherwise-reactive) lifetime. Since the dashboard card's ViewModel is created early (app startup/Dashboard load) and Spends home's only when the user actually navigates there, any transaction ingested in between the two moments fell after the dashboard's frozen upper bound and was silently excluded from its total while still counting in Spends home's later one - the two screens were never actually guaranteed to agree, and would keep drifting apart as more transactions arrived. Fixed both to bound the query by the actual *end of the current calendar month* instead (`monthStart.plusMonths(1)` minus 1ms) - a fixed, correct boundary that doesn't go stale as real time and new transactions move forward within the same month. No other ViewModel had this pattern (`Instant.now()` elsewhere is only ever used as a one-time `createdAt`/`updatedAt` stamp on a new record, not as a reactive query bound) - this was a two-occurrence, fully self-contained bug, not a systemic one.

- **On `claude/finance-sms-transactions-mcy7b5`, not yet in a PR** - fixed `FinanceCategorizer`/`LlmFinanceCategorizer` only ever seeing the regex-guessed merchant, never the full message, prompted by an owner-reviewed real example ("Rs. 56 debited from your paytm wallet on 14-07-2025 for irctc train booking" categorizing as `OTHER` with title "your paytm wallet" instead of something like a travel category with title "IRCTC Train Booking"). The title side was already correct in design (`FinanceTitleExtractor` always gets the full body - a bad title there points at the LLM call itself failing, e.g. a local model on an emulator that can't run local inference, not a prompt gap); the *categorization* side had a real, separate prompt-design bug: `categorize(merchantRaw)` was called with only the regex merchant string ("your paytm wallet" - zero signal about the actual purchase), never the message text that actually says what it was for. `FinanceCategorizer.categorize()` now takes `(merchantRaw, messageBody)` and sends both to the LLM; `categorizeSystem()`'s prompt explicitly instructs falling back to the full message's purpose when the merchant guess looks like an uninformative wallet/account descriptor, and the `CABS_TRANSPORT` hint now explicitly covers "a travel booking (cabs, buses, trains, flights)" rather than just ride-hailing/transit - covers the IRCTC case without adding a new category (flagged as a call worth revisiting if the owner would rather have a dedicated Travel category). The `merchantNormalized` dictionary-cache key is untouched - only the LLM call itself (reached solely on a cache miss) gets the richer input. New `IngestPipelineTest` case asserts the categorizer receives the exact full message body, not just the merchant guess. **Still open**: the owner confirmed an *online* model is selected, yet `finance.extract_title`'s LLM call still fell back to the regex merchant for that same message - `LlmService`/`LlmRouter` were re-read end to end and have no task-id- or provider-specific branching that would single out a new task, so this isn't explained by the router; unclear whether that specific test predates the model switch. Needs a fresh test message (now that the categorizer fix and defaulted-online-model are both in place) and, if it still falls back, a Logcat capture to see the actual `AppResult.Failure` reason.

- **On `claude/finance-sms-transactions-mcy7b5`, not yet in a PR** - `Txn.occurredAt` now uses a date explicitly written in the message body when one is found, instead of always being the notification's own post time (owner request, from the same IRCTC example - the message says "14-07-2025" but the captured transaction showed today's date, since a manually-backdated test SMS is the one case where "notification post time" and "the transaction's real date" genuinely diverge). New `ParsedTxn.statedDate: LocalDate?` populated by `TemplateParser` via two new regexes - `abbreviatedMonthDateRegex` (e.g. "22-Jul-26", already the fixture corpus's usual date style) and `numericDateRegex` (e.g. "14-07-2025", DD-MM-YYYY only, requiring a 4-digit year specifically so a short unrelated digit sequence - a reference or account fragment - doesn't false-positive as a date). `IngestPipeline.resolveOccurredAt()` combines a found `statedDate` with the notification's own time-of-day (most bank SMS state a date but not a time) to produce `occurredAt`; falls back to the notification's raw timestamp untouched when no date is found, which is correct for the overwhelming majority of real (same-day) messages. The fuzzy cross-source dedupe window deliberately keeps using the notification's actual arrival time regardless - that's about two notifications landing close together in real wall-clock time, not about what date either one's text claims. New `TemplateParserTest`/`IngestPipelineTest` cases cover both date formats, the no-date fallback, and a short-dashed-digits non-date (to confirm no false positive).

- **On `claude/finance-sms-transactions-mcy7b5`, not yet in a PR** - four Period mini-app UX fixes, all prompted directly by on-device screenshots (period home calendar, symptom log):
  1. **Period settings save was effectively dead** (`PeriodSettingsScreen`/`PeriodSettingsViewModel`) - not a persistence bug (`PeriodPreferences`'s DataStore read/write was already correct), but a UX one: the override field started blank next to a separate "computed from history" hint, so Save had nothing to act on until the user typed something first. Rewrote the field to pre-fill with the *effective* value (explicit override if set, else the computed default) and track it against a parallel "last-saved" string purely to gate the Save button on `text != savedText`; removed the separate Clear button entirely (clearing back to the computed default was never actually requested and only added a second, confusing action).
  2. **Calendar legend colors** (`MonthCalendar`) - Ovulation and Fertile window were previously just lighter/darker shades of Period's own pink, indistinguishable from Predicted-period at a glance. Gave them their own hues (lilac `0xFFB39DDB` for Ovulation, pastel green `0xFFC8E6C9` for Fertile window) and left Period/Predicted alone (solid vs. light pink already read as clearly related, both being actual bleeding days).
  3. **Horizontally-scrolling chip rows replaced with dropdowns**, everywhere in the app one existed for a single/multi-value pick-from-a-list selector: `SymptomLogScreen`'s symptom tags (new `ExposedDropdownMenuBox` multi-select - a `Checkbox`-in-`leadingIcon` `DropdownMenuItem` list where neither the item's `onClick` nor the checkbox toggle closes the menu, so multiple tags can be picked in one open/close cycle), `FinanceTransactionsScreen`'s category filter, and `FinanceTxnEditorScreen`'s account picker (both single-select `ExposedDropdownMenuBox`s). Left `DailyAnalysisScreen`'s date-strip `LazyRow` alone (the only other horizontal scroll left in the repo, checked via a full-repo grep) - a continuous date range is a fundamentally different affordance from a small enumerated peer-option list, and a horizontally-swipeable calendar strip is the standard, expected pattern for day navigation, not something that benefits from becoming a modal dropdown; flagged for the owner in case a dropdown was actually wanted there too.
  4. **Collapsed "Log period start"/"End period today" into one "Log period" button** (`PeriodHomeScreen`) - un-privatized `PeriodHistoryScreen`'s existing `CycleEditDialog` (renamed its title strings from "Add past cycle"/"Edit cycle" to "Log period"/"Edit period") so Home can reuse it directly instead of duplicating a dialog. `PeriodHomeViewModel` gained `openCycle` (the most recent entry with no `endDate`, if any) and a single `onLogPeriod(id, startDate, endDate)` replacing the old `onLogPeriodStart`/`onLogPeriodEnd`; the button always opens the same dialog, pre-filled with the open cycle (end date defaulted to today) when one exists, or blank when starting a fresh period - covering both "start a period" and "log a backdated one" without a second button, matching the owner's explicit "not necessary to add a separate [button] to add previous period."

- **On `claude/finance-sms-transactions-mcy7b5`, not yet in a PR** - owner follow-up on the previous bullet's flagged item: `DailyAnalysisScreen`'s date-strip `LazyRow` (31 days, horizontally scrolling) is now a `PetuPillButton` showing the selected date (or "Today") that opens a `DatePickerDialog`, matching the exact date-picker pattern already used by `FinanceTxnEditorScreen`/`SymptomLogScreen`/`PeriodHistoryScreen`. No more horizontal scroll anywhere in the app.

- **On `claude/finance-sms-transactions-mcy7b5`, not yet in a PR** - six owner-requested Spends fixes, `finance_database` v3->v4 (`MIGRATION_3_4`):
  1. **`Txn.sourceMessageBody`** - the captured notification/SMS text now lives on the transaction itself, shown read-only in the txn editor under "Original message". Deliberately not just a join back to `raw_message_records` - "Clear captured message history" (item 4 below) only ever touches that audit table, so a transaction keeps its own reference to what created it even after history is cleared.
  2. **`Account.balanceSetAt`** (nullable `Instant`) - an auto-created account with no balance-bearing message yet used to show a fabricated "₹0" that looked like a real balance; the Accounts list now shows "Unknown" until a real figure (parsed or manual) actually confirms one. Manual editing is back: tapping an account row opens a small `AccountEditDialog` (name + balance) - the only way to correct either now that the balance isn't always trustworthy from parsed messages alone. Migration backfills `balanceSetAt` for existing non-zero balances (a non-zero figure only ever got there via a real parse), leaving existing zero balances unset by default.
  3. **Review queue removed entirely** (`ReviewQueueScreen`/`ReviewQueueViewModel` deleted, `FinanceReviewQueueRoute` gone, Inbox top-bar icon gone). It was already mostly redundant with the existing "partial transaction, `needsReview` flag" pattern (#20 above) - `IngestPipeline` now extends that same pattern one step further: a message that doesn't parse *at all* (previously a dead-end `PENDING_REVIEW` `RawMessageRecord` with no visible result) now creates a `needsReview` stub transaction too (amount 0, direction defaulted to DEBIT, `sourceMessageBody` attached) instead of vanishing into a queue. Deliberately **not** routed through the cross-source dedupe/nearby-match check real parses get - every stub shares the same placeholder signature, so matching on those fields would incorrectly collapse two different unparseable messages arriving close together into one (covered by a new test). `FinanceRepository.getPendingReviewMessages()` and the now-unreachable `POST_NOTIFICATIONS` permission request (its only stated purpose - a "needs review" system notification - was never actually built) were removed as genuinely dead; `RawMessageStatus`'s `PENDING_REVIEW`/`DISMISSED`/`IGNORED_NOT_TRANSACTION` enum values are kept as-is despite being unreachable going forward, since deleting an enum case that pre-existing installed rows may already have serialized would crash `RawMessageStatus.valueOf()` on load.
  4. **"Clear captured message history" copy tightened** - the owner asked what it actually does (it wasn't obvious it doesn't delete transactions). Subtitle now spells out that it only deletes the raw notification/SMS text kept for de-duplication, that transactions (and now, per #1, their own saved message text) are untouched, and flags that a message captured again afterward may be re-processed since its de-dup record is gone.
  5. **Previous months/weeks on the spend card**: the Week/Month toggle removed earlier this session (owner decision, was wrapping onto two lines) is back, redesigned to avoid the same bug - prev/next (‹/›) arrows around the period label on their own row, the Week/Month `FilterChip` pair on a separate row below with nothing squeezed against a label. `FinanceHomeViewModel` gained `PeriodSelection(period, offset)` state (`offset` 0 = current, negative = that many periods back, never positive) driving a `flatMapLatest`-based reactive re-query of `getCategoryTotalsForRange` - not a frozen range computed once, the same class of bug already fixed once for this exact card (see the "this month's spend inconsistency" entry below).
  6. **Dashboard card bar chart labeled**: added a plain "Top categories" caption above the (still-unlabeled, still same-color) bar row - it previously read as a generic decorative graph. A fuller per-bar-labeled redesign was considered and deferred - dashboard card space is tight and this sandbox has no device to verify a denser layout wouldn't clip.

- **New: `:feature:investments` (roadmap P12), planned then started - PR1-PR6 landed (the full planned sequence), not yet in a PR.** The owner asked to plan a net-worth/investment tracker after researching 7 leading apps (INDmoney, Kuvera, ET Money, Zerodha Console, Money View, Empower/Personal Capital, plus a broader comparison surfacing Kubera/Monarch Money). Scope locked in via Q&A: net worth = assets minus liabilities (loans/credit cards/EMIs now tracked, not just assets); simple gain/loss only (`currentValueMinor - totalInvestedMinor`), not XIRR - no per-purchase ledger, one manually-maintained running "total invested" per instrument instead; ingestion extends to investment-related notifications (mutual fund/broker confirmations, bank/liability balance messages), with liabilities auto-creating from a confident parsed match at the same trust level as bank-balance instruments; exactly 4 asset types for v1 (`BANK_BALANCE`/`FD`/`MUTUAL_FUND`/`STOCK`, EPF dropped entirely rather than left as a half-supported dead end); INR-only. **Architecturally, this is a fully independent mini-app, not a `:feature:finance` slice** (ADR-010) - the owner was shown a lower-cost same-module alternative (reusing Spends' already-running notification listener, real DB foreign keys to its `Account`/`Txn`) and chose full independence anyway: own `investments_database`, own (future) `NotificationListenerService`, own template bank, duplicating a couple of small pure-function files rather than sharing them. This supersedes `finance.md`'s original P9c sketch (`Instrument`/`ValuationSnapshot` living in `finance.db`) entirely - see the new `00-overview.md#retired-mini-apps-2026-10-07` and `05-roadmap.md`'s new P12 entry.

  **PR1 landed**: module scaffold, `Instrument`/`Liability`/`ValuationSnapshot` entities + enums (`InstrumentType`, `LiabilityType`, `CompoundingFrequency`, `OwnerType`, `ValueSource`), `InvestmentsConverters`, `InvestmentsDatabase` (v1, `investments_database`), three DAOs, `InvestmentsRepository`+`RoomInvestmentsRepositoryImpl`, DB/repository Hilt modules. No new test files this PR - matches the original finance PR1 precedent (schema/DI wiring has no interesting pure-function logic yet; Room DAOs aren't unit-tested in this repo without Robolectric, which isn't used here). The v1 schema's JSON export (`feature/investments/schemas/.../1.json`) will only actually appear once a real build runs (KSP-generated, not hand-authored) - no local Android SDK in this sandbox, same caveat every other schema bump in this repo carries.

  **PR2 landed**: manual add/edit/list UI - `InvestmentsHomeScreen` (net worth headline, asset/liability subtotals and lists), `InstrumentEditorScreen` (type dropdown over the 4 types, type-conditional fields, `EditorDateField` for FD start/maturity dates), `LiabilityEditorScreen` (type dropdown over 3 types), `InvestmentsDashboardCard`, own `formatMinorAsRupees` copy, `AppTints.Investments` (pastel green, deliberately distinct from Period's own fertile-window green), `InvestmentsBackupContributor` (domain `investments`, v1 = `{instruments, liabilities, valuationSnapshots}`), `InvestmentsMiniApp` (`id = "investments"`, `displayName = "Net Worth"`, `order = 5`), `app/build.gradle.kts` now depends on the module - **the mini-app is live in the running app as of this PR**. New `InstrumentType.label`/`LiabilityType.label`/`CompoundingFrequency.label` extension properties, mirroring `Category.label`'s existing pattern in finance - caught and fixed one bug before it shipped: an early `CompoundingFrequency` dropdown draft used a raw `.name.lowercase()` transform that would have displayed `SEMI_ANNUALLY` as "Semi_annually" (literal underscore) instead of "Semi-annually".

  **PR3 landed**: `FdAccrualCalculator` (pure, `A = P(1+r/n)^(n·t)`, actual/365 approximation, value freezes at `maturityDate`) with known-answer unit tests for ANNUALLY/QUARTERLY/SEMI_ANNUALLY at real (hand-verified-exact) rates, a zero-rate case, a before-start-date case, a missing-field-returns-null case, and a self-consistent post-maturity-freeze case (asserts the value 2x past maturity equals the value exactly at maturity, rather than trusting a second hand-computed number) - the CI-verifiable value of this repo's pure-function-test convention, especially given no local build exists to actually run these. `AccrueFds` (the daily use case) + `FdAccrualWorker` (`@HiltWorker`), registered as `investments.fd-accrual` (distinct from the reserved-but-unbuilt `finance.fd-accrual` name). Added `InstrumentDao.getActiveByType`/`InvestmentsRepository.getActiveInstrumentsByType`, deferred from PR1 since nothing needed it until now. **Editor tweak, plus a bug caught while making it**: FD's "Current value" field is now read-only with a "Recalculated daily..." caption - but making it read-only would have left a brand-new FD's value field permanently empty and unsavable (nothing to type into, nothing pre-filled), so `InstrumentEditorViewModel.onSave()` now computes FD's `currentValueMinor` via `FdAccrualCalculator` itself (using today's date against whatever principal/rate/dates were just entered) instead of parsing the disabled text field, and `canSave` validates principal/rate directly for FD instead of the current-value text.

  **PR4 landed**: the deterministic parsing pipeline, pure Kotlin, not wired to any live ingestion path yet (that's PR5) - own `RawMessage`/`MessageHasher` (identical shape to finance's, independent per ADR-010), `InvestmentsRelevanceFilter` (OTP/promo exclusion + investment-keyword inclusion, mirroring finance's `RelevanceFilter`), `InstrumentNameNormalizer` (strips AMC plan/option boilerplate - "Direct Plan - Growth", "IDCW Option" - down to a scheme's distinguishing name, mirroring `MerchantNormalizer`), and `ParsedInvestmentMessage` - a **sealed interface with three shapes** (`BankBalanceUpdate`, `LiabilityBalanceUpdate`, `InstrumentPurchase`), a deliberate departure from finance's single flat `ParsedTxn`, since investments messages route to three structurally different outcomes rather than variations on one. `InvestmentSmsTemplate`/`InvestmentSmsTemplates`/`InvestmentsTemplateParser` extract each shape's fields via shared regexes (account tail, available balance, outstanding balance targeting "total due" specifically rather than "minimum due" which understates real debt, mutual fund scheme name via an "in `<name>`" pattern, stock ticker via a "BUY/SELL `<qty>` `<TICKER>`" pattern). **Deliberately stricter than finance's parser**: a bank/liability balance message with no extractable account-tail digits produces nothing at all, not a partial result - unlike finance's "amount is the only mandatory field, everything else degrades gracefully" philosophy, an account tail is the only way to know *which* instrument/liability a balance belongs to, so there's no safe partial result to fall back to. A purchase confirmation *is* still parseable without an identifier (there's a real amount) - it degrades to `ParseConfidence.MEDIUM` and would land in Pending Matches (PR6) rather than auto-matching, mirroring finance's degrade-gracefully spirit where it actually applies. New `InvestmentsRelevanceFilterTest`/`InstrumentNameNormalizerTest`/`InvestmentsTemplateParserTest` (10 fixtures, each hand-traced character-by-character against the actual regexes before being written, since this sandbox still has no way to execute Kotlin to verify them - the same discipline the original finance parsing PR used). **Flagged, same as finance's own template bank at this stage**: every template/regex shape here is illustrative, not verified against any real bank/AMC/broker's exact current wording - collecting a handful of real redacted messages (one AMC/RTA, one broker, one credit-card statement, one loan/EMI message) before PR5 goes live is the highest-value next step for accuracy, and `InvestmentsTemplateParserTest`'s fixture corpus is where new shapes should be added as they're found, mirroring finance's own established convention.

  **PR5 landed**: wires PR4's parser to a live capture path - **the ingestion loop is functionally complete**, though not yet reachable from any in-app UI (that's PR6). New `CapturedMessageRecord` entity (ingestion audit/dedupe, mirroring finance's `RawMessageRecord`) via `MIGRATION_1_2` (`investments_database` v1→v2, additive only - the three existing tables are untouched), `CapturedMessageDao` (unique-`contentHash` insert-or-ignore for free redelivery-dedupe, plus the ±3-minute `findRecentApplied` cross-source dedupe query), and `InstrumentDao.findByAccountTail`/`LiabilityDao.findByAccountTail` (the matching keys the pipeline needs). `InvestmentsRepository` grew the PR5 surface (`insertCapturedMessageIfNew`, `updateCapturedMessageResult`, `findRecentAppliedMessage`, `getPendingMatches`, plus snapshot/replaceAll for the new table). Own, fully independent `InvestmentsNotificationListenerServiceImpl` (ADR-010) - the module's first `AndroidManifest.xml` - reading the same two sources finance's own listener does (an illustrative broker/AMC/bank allowlist plus whatever the current default SMS app is), so a bank SMS relevant to both mini-apps is received and independently processed by both listeners, an accepted consequence of decision 8, not a bug. Own `InvestmentsConsentState` (DataStore-backed); the in-app consent screen that sets it is still PR6, so capture has no way to actually be turned on from within the app yet. `InvestmentsIngestPipeline` implements the full matching-policy table from `investments.md` §3: bank-balance and liability-balance updates both auto-create on first sight and overwrite on a matched account tail (symmetric, decision 9); instrument purchases never auto-create - a null-identifier or unmatched parse always files `PENDING_MATCH` rather than guessing, and a matched purchase only bumps `totalInvestedMinor` after a ±3-minute dedupe check finds no already-`APPLIED` record for the same owner+amount (covers a broker sending both a push notification and an SMS for one real trade; exact redelivery of the identical notification is already covered for free by `contentHash`'s unique index). New `InvestmentsIngestPipelineTest` (13 cases with a fake repository, mirroring finance's own `IngestPipelineTest` shape exactly) hand-traces the full matching table plus both dedupe paths, including a same-window no-double-count case and a just-outside-the-window case that deliberately does double-count, to prove the ±3-minute boundary is real rather than an unconditional dedupe. `InvestmentsBackupContributor` bumped to v2, adding `capturedMessages` (bodies stay on-device only in normal use, same as finance's raw messages, but do travel inside a user-initiated backup file like everything else in this repo). **Proactive fix, not a shipped bug**: `OwnerType`'s Room converters were written non-nullable in PR1 since only `ValuationSnapshot.ownerType` used it; `CapturedMessageRecord.resultingOwnerType` is nullable, so `InvestmentsConverters.fromOwnerType`/`toOwnerType` were changed to nullable signatures before this shipped, matching the nullable-safe pattern `CompoundingFrequency`'s converters already used since PR1. **Not yet built, both deferred to PR6 as planned**: `requiredPermissions` still doesn't list `NOTIFICATION_LISTENER`, and there's no in-app way to grant notification access, see consent copy, or review a pending match - notification access can currently only be granted by finding the service in Android's system settings directly. **Flagged, unavoidable in this sandbox**: no on-device pass exists yet for the listener actually receiving a real notification/SMS and correctly updating or auto-creating something - the plan's own Verification section calls this out as needing a real device pass, the same caveat finance's own notification listener carried at the same stage.

  **PR6 landed - this closes out the originally-planned PR sequence.** `requiredPermissions` now lists the `NOTIFICATION_LISTENER` special access (still no `POST_NOTIFICATIONS`, unchanged reasoning), so the shared permission UI can finally prompt for it - before this PR, notification access could only be granted by finding the service by name in Android's system settings directly. Two new screens close the loop PR5 opened: `InvestmentsSourcesScreen`/`InvestmentsSourcesViewModel` (own consent copy, structurally a copy of `FinanceSourcesScreen` but - unlike Spends' version - **never mentions an AI model**, since v1 ingestion has no categorization step at all to route anywhere) with a notification-access row and "clear captured message history"; `InvestmentsPendingMatchesScreen`/`InvestmentsPendingMatchesViewModel` listing every `PENDING_MATCH` `CapturedMessageRecord` with per-row actions. Both new routes get top-bar icons on `InvestmentsHomeScreen` (Inbox/Settings, the same icon choices Spends' home screen already uses for the same two concepts) - no numeric badge count, matching what Spends actually shipped for its own review queue rather than the plan's more aspirational "badge" phrasing. A design choice worth calling out: rather than persisting the parsed result alongside each pending `CapturedMessageRecord`, the Pending Matches screen **re-runs `InvestmentsTemplateParser.parse` on demand** against the stored raw fields - safe because the parser is a pure function, so it reproduces byte-for-byte whatever the pipeline saw the first time, without a second column/table to keep in sync. Since bank/liability balance updates never actually reach `PENDING_MATCH` (both auto-create or overwrite unconditionally per the symmetric policy), only `InstrumentPurchase` parses ever show up with a usable hint here - a totally unparsed message (parser found nothing at all) only offers "Dismiss", the same asymmetry Spends' own review queue accepts for messages it can't parse either. "Match existing" opens a small dialog listing same-type instruments (loaded on demand, not added to the main state flow) and bumps the chosen one's `totalInvestedMinor`; "Add as new" navigates to `InstrumentEditorRoute` with three new optional prefill fields (`prefillType` as the type's `.name` string rather than the enum itself - route arguments are kept to primitives only here, since kotlinx.serialization's support for custom enum route arguments has no local build to verify against; plus `prefillIdentifier`/`prefillAmountMinor`) and a `prefillCapturedMessageId` that `InstrumentEditorViewModel.onSave()` resolves on save - both manual paths write the exact same `CapturedMessageStatus.APPLIED` result fields the automatic pipeline would have, per the original plan. No new test files this PR, matching PR2's precedent: this is UI/ViewModel wiring over already-tested parsing and repository logic, and this repo doesn't unit-test Compose screens or trivial ViewModel plumbing without Robolectric (not used here).

  **Found and fixed a real doc inaccuracy while wiring this PR's dashboard card and Apps-grid tile**: `00-overview.md`'s "add mini-app" checklist claims "no shell edits" for everything including the dashboard card, but `AppNavHost.kt`/`DashboardScreen.kt`/`AppsScreen.kt` actually hand-wire every mini-app by name (`registry.byId("...")`, a named `onNavigateToX`/`xDashboardCard` parameter per app, an explicit `AppIconTile` per app) - only `notificationChannels`/`workers`/`backupContributor`/`settingsEntries` are genuinely registry-driven. Added the three files' worth of mechanical per-app wiring this PR needed, and corrected `00-overview.md` to say so explicitly rather than leaving the next mini-app to rediscover the same gap.

- **On `claude/periods-70aojc`, not yet in a PR** - four more Period fixes, owner-requested directly (no device repro attached this round):
  1. **`CycleEditDialog` now only takes a start date.** Previously asked for both start and (optional) end date; end date is now always derived automatically - the effective average period length (override, else computed history, else `CycleCalculator.DEFAULT_PERIOD_LENGTH_DAYS`) for a fresh log, or the cycle's *own* already-known length when editing an entry that already has a real end date (so nudging a past cycle's start date doesn't silently reset its recorded length to the population average). Shown as read-only "Expected to end <date> (<n> days)" text next to the single Start date picker. Removes the now-unneeded enabled-gating and Clear button; `PeriodHomeScreen`'s `.copy(endDate = LocalDate.now())` pre-fill hack for "end today's cycle" is gone too since there's no manual end-date field left to pre-fill.
  2. **Ovulation/fertile-window projections now apply the user's Period Settings overrides**, closing a real drift: `CycleCalculator.computeStats`/`getCycleStats()` already overlaid the cycle/period-length override onto the *text* summary, but `PeriodHomeViewModel`'s calendar highlighting called `CycleCalculator.projectFutureCycles`/`retrospectiveOvulations` directly on raw entries, bypassing the override entirely - so with an override set, the calendar's predicted/ovulation/fertile-window shading could visibly disagree with what the text above it said. `computeStats`/`projectFutureCycles` both gained optional `cycleLengthOverrideDays`/`periodLengthOverrideDays` params (default `null`, so every existing call site/test is unaffected); `PeriodRepository` gained `getCycleProjections()`/`getRetrospectiveOvulations()` so the override overlay lives once in the repository (mirroring `getCycleStats()`) instead of being recomputed ad hoc in a ViewModel. New `CycleCalculatorTest` cases cover the override params directly.
  3. **Symptom logs not saving reliably, traced to a real race**: `SymptomLogScreen`'s tag picker is a multi-select dropdown that deliberately stays open across taps so several symptoms can be logged in one go - but `SymptomLogViewModel.onTagToggled` decided insert-vs-delete from a UI-held `existingLogIdsByTag` snapshot that only refreshes after a DB round-trip completes. Two taps on the same tag issued faster than that round-trip both saw "not logged yet" and both inserted, leaving a duplicate row that a later single toggle-off couldn't fully clear (deletes only one of the two ids, so the tag silently stayed logged). Fixed by serializing `onTagToggled` behind a `Mutex` and re-reading the current row fresh from the DB (new `SymptomLogDao.getForDateAndTag`/`PeriodRepository.getSymptomLogForDateAndTag`) right before deciding, instead of trusting the cached snapshot - closes the race regardless of tap speed.
  4. **No way to see logged symptoms**: added a real history list to `SymptomLogScreen` (`SymptomLogViewModel` now also collects `getAllSymptomLogs()`), grouped by day, most recent first, each row showing that day's tags + note with tap-to-jump-to-that-date and a delete action - mirrors `PeriodHistoryScreen`'s cycle list. Also **symptom days now show on the month calendar**: `PeriodHomeViewModel`/`MonthCalendar` gained `symptomDatesInMonth`/`symptomDates`, rendered as a small amber corner marker (not a background tint, since a symptom day can genuinely overlap period/predicted/fertile shading) plus a legend entry.

- **`claude/overall-qb6kja` merged (#81)** - an app-wide visual/UX punch list from the owner (numbered 12-18 in their own tracking, not this doc's phase numbering):
  1. **Back button touch target/visibility** (`PetuTopBar`): the "‹" was a bare `Text` glyph with no padding - no minimum touch target and easy to miss. Replaced with a real `IconButton`/`Icons.AutoMirrored.Filled.ArrowBack` (standard 48dp target, `PetuInk`-tinted for contrast). New dependency: `:core:designsystem` now pulls in `androidx-compose-material-icons-extended` (previously only feature modules did).
  2. **Headings font swapped app-wide**: `Typography`'s `display*`/`headline*` styles were `InstrumentSerif` (a narrow, tall italic/serif face) - now `InstrumentSans` (SemiBold), matching every other text style. Removed all ~15 explicit `fontFamily = InstrumentSerif` call-site overrides scattered across dashboard cards/screens (they'd otherwise have kept forcing serif despite the `Typography` change) and the now-dead `InstrumentSerif` `FontFamily` val itself.
  3. **Base colours switched from a dull cream/beige to a bright white** (`PetuCream`/`PetuCreamDeep`/`PetuCardOnCream`/`PetuBentoBackground`/`PetuBarTrack` in `Color.kt`) - the existing per-mini-app pastel tints (`AppTints`) are the "light tint of pastels" layered on top, unchanged.
  4. **User-selectable accent colour** (Settings > Theme, repurposed): new `AccentColor` enum (`:core:designsystem`) - Lilac/Sky/Rose/Amber/Sage, each a deep/container pastel pair - applied as `PetuTheme`'s `primary`/`primaryContainer` over the always-light base. `PetuBottomNavBar`'s selected-tab pill now reads `MaterialTheme.colorScheme.primaryContainer` instead of a hardcoded lavender, so the picker actually has a visible effect; Material3 defaults (buttons, checkboxes, radio buttons) pick it up for free. Settings' "Theme" dialog is now a colour-swatch picker instead of Light/Dark/System.
  5. **Dark theme removed entirely** (owner: "it sucks") - `PetuTheme` dropped `darkTheme`/`dynamicColor`/`DarkColorScheme` outright; light is the only mode. `ThemeSettings`'s stored `Theme` (LIGHT/DARK/SYSTEM) enum became `AccentColor`; `ShellBackupContributor` bumped to payload v2 (`theme` → `accentColor`) - a v1 backup's old theme value doesn't map to a colour, so it's ignored on import (only `defaultModelId` restores from a v1 payload), same pattern as the existing legacy-v1 handling elsewhere.
  6. **Multi-select delete** added to `FinanceTransactionsScreen` (Spends) and `SavedMealsScreen` (Meals): long-press a row to enter selection mode, tap to toggle further rows, a top-bar trash action bulk-deletes with a confirmation dialog (loops the existing single-item repository delete call - no new bulk DAO methods needed). `PetuListRow` gained optional `onLongClick`/`leading` params (both default to the old behaviour) to support this without a bespoke row for Finance.
  7. **Fixed a real dead-gap bug in the Spends dashboard card**: `FinanceDashboardCard` was the only dashboard card using `fillMaxHeight()` + a `weight(1f)` spacer `Box` to push its bar-chart to the bottom - since it sits in a `Row` next to the (taller, stacked) Nutrition+Todo column, this stretched the card and left a large blank void above the bars. Removed the forced `fillMaxHeight()`/spacer (both in `FinanceDashboardCard.kt` and its `DashboardScreen.kt` wrapper `Box`) so it now sizes to content like every other dashboard card. Also matched `FinanceHomeScreen`'s section spacing to every other mini-app home screen (18dp → 14dp).

  All CI-verifiable (compiles + unit tests), but this is fundamentally a visual/UX change - **needs an on-device look**, especially: the accent-colour picker's actual visible effect, the back-button/checkbox touch targets, and the Spends dashboard-card gap fix, none of which a JVM-only CI run can confirm.

- **Play Protect Compliance & Hardening (P10, in progress on this branch)**: fixed the on-device "Unsafe app blocked" warning by unifying the app identity and de-risking the notification-listener capture logic.
  1. **`applicationId` unified to `com.srikrishna.petu`** (#84): previously `com.example.nutritrack`, then briefly `com.example.petu`. This aligns the app's binary ID with the owner's personal identity, satisfying Play Console requirements and reducing generic template heuristics. **Action required**: requires a full uninstall of the old app before installing the new one.
  2. **Internal renames (SMS → Message)**: `SmsTemplate` → `MessageTemplate` (finance), `InvestmentSmsTemplate` → `InvestmentMessageTemplate` (investments). Reflects that Petu now processes notifications from any transactional app, not just the SMS app, and reduces the "SMS-sniffing" signature scanners look for. `TemplateParserTest`/`InvestmentsTemplateParserTest` fixtures updated to use `msg()` instead of `sms()`.
  3. **UI & Documentation Clarification**: `FinanceMiniApp` permission rationale and `FinanceSourcesScreen` strings updated to be precise about "message notifications" instead of raw SMS. GitHub Actions workflow description updated to point at ADR-009's Play-only (historical-SMS-free) status. CI-confirmed green. **Needs an on-device reinstall pass** to confirm Play Protect no longer blocks the install.

  **Follow-up, merged (#83)**: #81's merge landed alongside an unrelated, already-broken PR (#82, `claude/finance-sms-transactions-mcy7b5`) that had never actually compiled clean - 6 real pre-existing bugs (a missing `Category.OTHER` constructor arg in `IngestPipeline.ingestUnparsed`, a delegated-property smart-cast failure in `FinanceTxnEditorScreen`, three `investments` model classes with `LocalDate` fields and no `KSerializer` for kotlinx.serialization to use, two positional-argument `ValuationSnapshot(...)` calls shifted by #82's own concurrent field reordering, and a nullable/non-null `onDateSelected` callback mismatch in `InstrumentEditorScreen`) that broke `main`'s CI. Diagnosed via `get_job_logs` (19 compiler error lines, traced to exactly 6 root causes) and fixed on this same branch, restarted from `main` and re-merged.

  **Follow-up, in progress on this branch (restarted from `main` again per the merged-PR protocol) - a real on-device crash, reported directly by the owner via a pasted logcat**: `FATAL EXCEPTION: main` / `IllegalStateException: Migration didn't properly handle: accounts(...)` on first launch after the #81/#83 upgrade. Root cause: `Account.balanceSetAt` (added by `MIGRATION_3_4`) declared `@ColumnInfo(defaultValue = "NULL")`, but the migration adds the column via a bare `ALTER TABLE accounts ADD COLUMN balanceSetAt INTEGER` with no `DEFAULT` clause at all - Room only validates a column's default against the live schema when the annotation explicitly sets one, and an explicit `"NULL"` doesn't reconcile against a genuinely-omitted default, so validation throws on first launch post-upgrade. `Account` is declared first in `@Database(entities = [...])`, so its table is validated (and fails) before `Txn`'s - which has the *identical* latent bug on two of its own columns (`sourceApp`, `sourceMessageBody`, both added by the same v2->v3/v3->v4 migrations the same bare-`ALTER TABLE`-no-`DEFAULT` way) that just hadn't surfaced yet. Fixed all three by removing the `defaultValue` annotation entirely, matching `Txn.rawMessageHash`'s already-working precedent (same bare-`ALTER TABLE`-added, nullable, no-`@ColumnInfo` shape, never crashed) - Room skips default-value validation when the annotation leaves it unspecified. CI-verifiable (compiles + existing tests), but **the actual fix can only be confirmed by the owner reinstalling on the real device that hit the crash** - no sandbox here has a device/emulator to reproduce a Room migration crash against a real upgraded on-disk database.


**2026-09-28 split amounts, nutrient layout, and model-download hardening (PR #118):**
Spends split creation/editing now supports exact rupee/paise allocations in addition
to equal and percentage modes. Every participant except the final one is editable;
the last participant is the live remainder on every keystroke, and the repository
validates positive integer-paise shares that add exactly to the original amount
before committing the same replay-safe revision/outbox flow used by percentage
edits. Nutrition detail/edit drafts canonicalize known nutrient units again on load
and render unit labels single-line so verbose AI strings such as "milligrams" no
longer break the narrow value rows. Local-model downloads now pin Hugging Face
artifacts to immutable repository commits instead of mutable `resolve/main` URLs,
refresh stale upstream checksums, require valid Content-Range offsets before
appending a partial download, request identity encoding, and retry one clean
download if a resumed file fails checksum. Settings > AI Models now uses a
provider dropdown followed by a provider-filtered model dropdown; Anthropic is
visible again, while Local models remain disabled until downloaded. The durable
Nutrition text/voice background-analysis path from PR #116 remains the meal-add
behavior for downloaded local models: the pending meal is saved immediately and
WorkManager fills in nutrition later.

## Remaining

After PR #99, remaining work is intentionally narrow:

- **CI gate for #99:** keep iterating until the latest synthetic-merge run is fully
  green. Do not treat earlier green runs as evidence for a later head.
- **Physical-device acceptance:** verify encrypted two-phone shared expenses
  (pairing-code comparison, background service, reconnect/replay), encrypted backup
  export/import/recovery password, local LiteRT-LM in airplane mode, Fitbit OAuth,
  shell navigation/layout, and installing/updating the signed release artifact.
- **Final package/namespace rename:** `applicationId` is
  `com.srikrishna.petu` while source namespaces remain under `com.example.petu`.
  A final `com.petu.*` tree is blocked on the owner choosing the permanent id;
  never invent it in an unrelated PR.
- **Formatting baseline:** #99 adds `.editorconfig` plus
  `verifySourceHygiene` (privacy-safe logging, whitespace/final-newline and
  placeholder checks). A full Spotless/ktfmt baseline should be its own mechanical
  PR so formatter churn does not obscure behavioral hardening.
- **Dependency verification:** Dependabot, the centralized version catalog, Gradle
  wrapper checksum/validation and tagged dependency-graph submission are in place.
  Full Gradle dependency-verification metadata/locking remains a focused follow-up;
  GitHub dependency-review enforcement is unavailable for this private repo unless
  GitHub Code Security/Advanced Security is enabled.
- **P13 onboarding:** app-level first-run welcome tour plus independent first-open
  mini-app tours, replayable/resettable without touching feature data. Explicitly
  deferred by the owner until after hardening/device verification.

**Owner-deferred audit choices (not accidental TODOs):** do not remove build-baked
Gemini/OpenAI credentials from owner-produced builds, and do not reintroduce a
Finance-only online-AI privacy/default-model gate, unless the owner explicitly
revisits those decisions.

**Still intentionally out of scope:** a general Petu backend/cloud sync. Add one
only for a concrete requirement such as account recovery, true remote multi-device
sync, centrally funded AI, or non-LAN group expenses.

## Release checklist (rough — refine when P10 starts)

- [ ] All P0–P9 phases landed and smoke-tested on-device
- [ ] Backup v2 round-trip verified (export → wipe → import → equivalent state)
- [ ] Identity rename executed (data migration path proven first)
- [ ] Release build: minify + resource shrinking + real signing config (not the shared debug key)
- [ ] Store listing assets, privacy policy (needed given AI/Fitbit/finance data handling)
- [ ] Play Store review pass (target API level, permissions justification, data-safety form)
