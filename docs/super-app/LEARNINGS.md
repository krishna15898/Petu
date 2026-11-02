# Reusable engineering learnings

## Purpose

Topic-based findings that prevent repeated mistakes. Standing procedures live in
[SDLC](SDLC.md), coding rules in [Development](DEVELOPMENT.md). Update a finding in
place; task chronology and measurements belong in Notion/PR evidence.

## Durable remote cleanup after local deletion

Deleting the local row before calling WorkManager leaves a process-death/enqueue-failure
gap. Persist a device-local outbox in the same database transaction as local removal,
then recover retained intents at startup. Store the attempt count before sending so
re-enqueue cannot reset a bounded retry policy. Retire success/failure before returning
the work result and let new-format resumed work with no intent exit without sending.
Keep cleanup outside portable archives; imported rows must not create remote deletions.
An upload can return a new ID after the meal has disappeared. Atomically attach
only that ID to live state or queue cleanup; never write the old meal snapshot back.
Protect the already-started bounded creation/ID-retention section from caller
cancellation, and queue stale-generation results without attaching to restored rows.

## Android and visual feedback

Actual Compose rendering is possible in cloud sessions: native Robolectric graphics
with Roborazzi can render real screens. Inspection found touching meal buttons despite passing
assertions. Fixtures do not establish navigation/services/persistence/live AI.
See [cloud UI testing](CLOUD-UI-TESTING.md); adoption remains optional/local.

A headless API 29 x86_64 emulator can boot without KVM and accept
real ADB navigation, keyboards, saves and screenshot capture. Software CPU/graphics
is slow; inspect activity/logs after wait timeouts before treating them as crashes.
Keep ANR reasons, trace timestamps and lifecycle events distinct: a later framework
window-attachment stack does not identify earlier service-startup work or prove an
emulator-resource cause. Keep notification snapshot IPC and extras parsing off the
main callback thread, preserving its original restore fence.

An `am start` success can merely bring an existing fixture task forward. Verify the
expected notification ID/body in Android's notification manager before counting a
capture or ignored-notification case; an unposted event proves neither behavior.

The analysis-rule editor uses a full-screen dialog, with no draggable sheet or
swipe-to-dismiss path. Its own window receives platform Back: first clear focus and
hide the keyboard, then a subsequent Back leaves the editor. Do not restore the old
sheet hide/dismiss behavior. Verify keyboard Back, page Back and reopening the draft.

Native inference is deliberately guarded on emulators after a native SIGILL.
[Functional testing](FUNCTIONAL-TESTING.md) owns the reusable interaction procedure.

Scaffold padding reserves its bottom bar, not its floating action overlay. When
an overlay obscures interactive rows, use a reserved action area or explicit safe
layout rather than assuming content padding is provided automatically.

Scroll the full page/sheet and nested regions before diagnosing hidden content.
Period's original logging action was reachable by scrolling; moving actions above
its calendar improves discoverability, not recovery of a missing action. Compare
matching data/geometry/font/theme/scroll states. Valid PNGs may fail a client's file
preview; verify decoding and render directly, then provide stable review links.

## CI cost interpretation

Unit job duration includes setup and compilation, not just test execution. Two
Android test forks share the worker budget; TestKit stays serial. More shards repeat
cold setup. Compare elapsed time and summed runner-minutes before changing topology.
XML summaries report counts without rerunning tests. Keep measurements in Notion.
Removing retired modules must preserve retained coverage and upgrade compatibility.

## Cache correctness and dependency graphs

Strict configuration caching needs declared inputs and task actions independent of
Project; provider-based version metadata must update manifests and BuildConfig.
Tests verify reuse and invalidation, not merely a cache-storage success message.
Per-job caching works without secrets. Persistent encrypted project state requires
a dedicated key and separate job/graph namespace; never cache its default keystore.
The owner currently chooses per-job caching, so do not re-request secret setup.

PR merge-ref caches are scoped to that PR, not arbitrary future PRs/main. Build
version/baked-input changes invalidate relevant APK/R8 outputs. Only the APK job
writes shared Gradle state; units separately cache Robolectric jars. Dependency
submission needs a fresh resolved graph with configuration caching disabled.
Repository-managed submission is separate from YAML; an approved disable request
returned 422, so do not claim the old setting changed through the replacement file.

Read-only home directories require writable Robolectric/Maven cache locations.
Use an external Gradle init script/environment where necessary; do not weaken test
assertions or commit session-specific cache paths. Current setup reads compile SDK
from the version catalog, including major/minor platforms such as 37.2.

## Runtime and asynchronous compatibility

Android uses ICU for regular expressions; host-JVM acceptance does not establish
Android acceptance. Escape both literal braces in placeholder patterns, and replay
a saved title-correction rule against a later notification on the actual device.
A rule can save successfully while its rendering expression fails only at capture.

Type-safe Navigation enum arguments are resolved by their fully qualified class
name from the serializer descriptor. Annotate route-argument enums with `@Keep`
and include their names in the minified mapping gate. A debug navigation pass
cannot detect this release-only launch failure; run the actual R8 APK too.

Ktor 3 moves channel read/write operations to extensions and changes line-read API;
retain bounded reads, split UTF-8 and final-line/interrupt regressions when adapting.
Native library bumps require runtime dependency/ABI checks, not compile-green alone.
Verify JNI lookups in the minified release APK too: a working debug build and a
successful R8 task can still ship missing native-facing methods. Keep rules and
the packaged-DEX contract gate are owned by [ADR-004](adr/ADR-004-local-inference-litertlm.md).
Capabilities describe the exact artifact and adapter, not the model-family name.
Nutrition's photo caller can send image-only content with system instructions;
capability tests must cover that real shape rather than requiring invented text.

LiteRT 0.17.1 gives llguidance raw SentencePiece/BPE vocabulary spellings (#3510).
A required literal space can fail at token commit; formatting whitespace can instead
consume the context limit. Test the exact task schema, not just a one-number demo.
Use the owning adapter's tokenizer-aware whitespace annotation, compact ASCII
nutrition keys and strict canonical conversion; do not drop JSON constraints or
repair an incomplete reply. Disable MTP before engine construction for constrained
calls (#3944). Avoid repeating the schema in a small model's prompt and bound output.
Actual schema/serializer success still does not establish useful values: test changed
amounts, quantity edits and macros, including the exact failing input. Keep measured
quality failures visible and distinguish live Linux execution from Android acceptance.

Cancelling a coroutine does not interrupt a synchronous native inference call.
LiteRT 0.17.1 documents CancelProcess for async inference only, with a reported
mid-decode cancellation teardown hang (upstream #2422); single-use async conversations
also can omit terminal callbacks (#3266). Retain synchronous generation on its
dedicated inference thread and preserve ownership until native returns normally.
Discard results/errors after cancellation. Durable row deletion and notification
clearing are immediate, but do not claim already-running native CPU work is stopped.
Test with an actually blocked call, including late success/failure and cancellation
before admission. Use an interrupted-native path only after its exact SDK lifecycle
is verified; coroutine cancellation alone proves neither safe interruption nor cleanup.

Cold WorkManager startup exposed a cleanup regression's five-second wall-clock
assumption on a real runner. Use WorkManagerTestInitHelper with synchronous executors
for its real database/cancellation assertions; close its test database afterward.
Fix scheduling nondeterminism instead of masking it with automatic retries.
Likewise, a `runTest` timeout can advance before hardcoded `Dispatchers.IO` work
returns. Inject the existing IO dispatcher and share the test's scheduler when
awaiting notification-label/tracking state; do not lengthen or retry the timeout.

Compose formatting must read observable configuration locale, so date/time labels
update on locale changes. New lint rules exposed non-observable reads in the shared
date picker, transactions, Nutrition and Period; fix their state ownership rather
than suppressing the checks.

## Failures, replay and persistence

An in-memory failure pause does not survive Android process death. Persist
network-specific pause/errors locally and reset only on explicit Retry; exclude
these device-specific gates deliberately from portable backups. Unrelated new work
must remain eligible. Clients without expectSuccess need explicit status checks
before decoding; Fitbit 401 expires credentials without replaying the failed call.

Shared-expense retry is a versioned/idempotent ledger operation; allocation edits
must not mutate a delivered revision in place. Retain remote-operation handles
until success, including local records needed to retry synced-item deletion. Nutrition meal deletion
is the owner exception: remove locally first and retain only the remote ID in bounded,
device-local WorkManager cleanup.
Generation checks reject stale AI results after retry/delete/import. Precisely
cleaning retired stores includes WAL/SHM/journal and DataStore scratch sidecars,
while retaining live domains and backup archives.

Provider-level limits must be asserted at the serialized HTTP boundary. A new
LlmRequest field is ineffective if an adapter omits it from its DTO; verify both
structured and ordinary request shapes without live paid calls. Performance data
must keep task, outcome, sample count and hardware scope visible: a short failed
attempt is not evidence of fast successful inference, and desktop timings are not
phone measurements.

## Live state, release evidence and documentation

Fetch current main and inspect open/merged PRs before preparing a batch. A merged
branch's earlier history is done; Notion progress is a snapshot, not proof of live
GitHub state. Read the actual error step: a zero-runner/zero-step Actions failure is
an external allocation condition, not a compiler failure. Codespaces is a manual
fallback with separate core-hour allowance and limited admin permissions.

Actions artifact quota can fail publication after successful APK compilation.
A successful assembly is not hosted CI success or a downloadable artifact. Direct
Release uploads avoid duplicate APK artifact storage. Verify locally before
ready-PR APK builds; tests/lint stay local. Retain the promotable APK during the PR
so main validates/signs/uploads the same bytes without recompilation. No AI provider credentials may enter compiled builds. Only public OAuth client
configuration belongs in candidate inputs; production signing credentials belong
exclusively to main. A YAML environment name alone does not prove reviewer protection.
For an explicit merged-PR candidate refresh, validate the exact recorded merge
commit. Squash/rebase merges do not preserve the original PR head as an ancestor;
open PR candidates still require that head in their tested merge ancestry.
A selected candidate's integrity/source failure must stop promotion. Skip unrelated
producers, but never hide a failed validation by choosing an older APK.
Verify repository settings. Install SDK command-line/signing tools explicitly rather
than assuming `sdkmanager` is on the hosted runner's PATH. Preserve exact
source/version/checksum and certificate gates; signing success does not establish
hosted app tests. PR Release notes describe concrete user impact/runtime upgrades.
Unpublished drafts are absent from the tag lookup endpoint. Use authenticated
paginated release listings and IDs; reject duplicate draft tags and choose a new
tag while preserving partial drafts. Probe uploads.github.com through configured
proxy/TLS before creating staging; allowed API reads do not imply upload access.
Topic-owned docs and a short root task router avoid contradictory dated updates
and repeated context loading. [Documentation guide](DOCUMENTATION.md) owns upkeep.
