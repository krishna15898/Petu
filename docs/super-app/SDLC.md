# Development lifecycle

## Orient and scope

Read root `AGENTS.md`, then only the task-relevant chapters in its map. Check current
main, branch and open PRs before trusting status notes. Trace the production caller,
state/repository, persistence/runtime, backup and tests. State the invariants and
implement the smallest coherent change across all affected layers.

Prefer buildable, reviewable slices. Follow up on the same open PR; after merge,
start from latest main rather than stacking on already-merged history. Fetch and
compare `HEAD...origin/main` before a reviewable push; resolve conflicts locally.
Refactors preserve behavior unless the requested scope explicitly changes it.
Do not add contracts or abstractions for a future phase before they are needed.

## Local verification

Run `bash scripts/preflight.sh` for Kotlin/Java/Gradle/catalog/manifest changes.
It compiles production, unit and androidTest sources and checks architecture/hygiene.
`bash scripts/install-git-hooks.sh` installs the source/build-only pre-commit hook.
Use `TESTING.md` for the minimal meaningful checks and local lint/link validation.
Use controllable schedulers for async tests, not retries to conceal flakes.

Install the final debug APK in a local emulator before app pushes and follow
[functional testing](FUNCTIONAL-TESTING.md). Broad shared/runtime changes require
the whole-app smoke matrix. Documentation/tooling-only changes without app impact
are exempt. Optional production-screen fixtures are fast feedback, not OS/native
acceptance. Record actual passes and blocked integrations separately.

## Drafts, CI budget and review

Keep work local or in draft while developing. Complete scoped changes together,
resolve main conflicts, then pass the full retained local verification before
pushing a completed batch and marking the PR ready. Never use hosted CI to discover
routine failures that can be caught locally. For later review fixes, verify locally
before each batched push. Return to draft before further planned development.

Ready PRs run `Android CI` APK builds automatically on open, synchronization,
reopen and readiness. Draft PRs skip Android jobs; returning to draft cancels
obsolete verification. Labels do not start or cancel CI. Explicit manual dispatch
can verify APKs too. Main merges skip `verify-pr` entirely and run only production
release publication, without a debug build. Superseded PR runs cancel; main runs
serialize so publication is not interrupted.

All unit, helper, integration, instrumentation and device tests run locally only,
as does lint. Keep every retained test; removing hosted execution never removes
local coverage. Run the full local unit/helper/compile/R8/lint gate before batched
pushes, and affected device/integration acceptance locally when available. Report
unavailable live integrations honestly. Do not use hosted jobs as a test runner.

Hosted verification builds debug and release R8 APKs, checks source/module guards
and packaged JNI/navigation/version contracts, in the `verify-pr` build job. It does not compile androidTest sources, execute
unit/helper/device tests or run lint. Skipped, failed or cancelled builds cannot
satisfy the build gate. [Workflow rules](../../.github/AGENTS.md) own the implementation.
Keep build caching and strict Gradle configuration caching; incompatibilities fail.
Use standard Ubuntu x64 runners and empty provider keys in PR jobs.

After a verified merge to main, CI builds with the existing owner provider inputs,
signs with the existing production key and publishes a signed semantic Release.
PR jobs cannot publish or access production secrets. No unsigned Release staging
or APK artifact promotion is used. Local passes, hosted builds and signing are
separate evidence. Existing branch protection is an owner/admin setting; restoring
CI does not authorize a merge.

Poll review comments/unresolved threads after pushes and while review/CI runs. Fix
relevant findings, verify and resolve satisfied threads; repeat until no actionable
comments remain. Save reusable accepted feedback in its owning guide/spec. If a
comment conflicts with saved instructions, ask the owner which to choose and
continue independent work while waiting.

## Failure diagnosis and environment limits

Own routine compilation/test/lint/R8 failures: inspect the actual failing report and
fix the root cause. Exact-source local verification is required before hosted verification; an
older green run does not verify newer source. Local passes are not "hosted CI green."
A seconds-long job with no steps, runner_id 0 and no logs did not execute the repo;
investigate Actions/account/runner allocation rather than changing app code.

A successful build or signature does not prove a Release exists. Check creation,
asset upload/readback and publication separately. Release API failures must retain
HTTP status and GitHub's rejection reason while redacting configured credentials;
the generic secret-command error guard must not hide release metadata errors.

Verification and signing Actions use standard ubuntu-24.04 x64. Codespaces core-hours and hosted
minutes are separate allowances; stop idle resources and retain writable SDK/Gradle
caches. Integration tokens may not change admin/billing settings. Never print
secrets or claim YAML changed a managed workflow setting.

## PR evidence and landing

Update contracts and reusable Learnings with code, and project status in Notion, following
[documentation maintenance](DOCUMENTATION.md). UI descriptions embed actual matched
before/after images and device/flow results, including affected keyboard/dialog and
scroll states. Upload synthetic screenshots directly through GitHub's PR editor and
embed them in the description. Do not upload routine PR pictures to Notion or replace
inline images with links to an external gallery. Never commit screenshots, project
plans or progress records. If direct upload is unavailable to the agent, report that
limitation; do not silently choose another image host. No generated mockups.
Flag unsupported live/device checks accurately. Do not merge without user authority;
a request for autonomous merge-on-green is a scoped override for that run only.

## Release procedure

The normal delivery path is local verification → ready PR hosted checks/review →
owner-authorized merge → automatic signed Release. Do not merge without authority.
Local-only unsigned Release staging and manual signing dispatch are retired.

1. Run all retained unit/helper tests, affected integrations/device acceptance,
   production/unit/androidTest compilation, R8, lint and package checks locally.
   Push the verified batch; ready PR CI builds APKs and checks packaged contracts.
2. Resolve Codex review findings and verify the latest PR head. Main merges skip
   the PR verification job. A separate production release-only build must succeed
   before signing/publication; there is no dependency on the skipped PR job.
   Direct pushes without a merged PR and documentation-only merges do not release.
3. CI resolves and reserves a stable semantic tag at the exact merged source before
   the long build, instead of creating the tag during post-build Release creation.
   An API rejection stops before compilation with a safely redacted reason. Preserve
   a reserved tag on later failure and use a fresh semantic version; never overwrite
   it. Build with the existing Fitbit/Gemini/OpenAI/Claude GitHub build secrets. No paid live calls are tests.
   Its version code exceeds all signed deliveries, including previous local
   prereleases, so the APK can update the installed app without losing data.
4. A main-only job signs with the existing production key, checks the certificate,
   package/version, alignment and actual packaged JNI contract. Never generate a
   replacement key, uninstall/clear app data, expose credentials or overwrite an
   existing Release/tag to work around failure.
5. Upload only `petu-release.apk`, `signed-build.json` and `SHA256SUMS` to the final
   signed draft. Download and verify the bytes/certificate before publishing it.
   No unsigned APK or unsigned staging Release is published. If signing/upload or
   verification fails, leave any partial signed draft unpublished for inspection;
   do not retry by deleting or overwriting it. Hosted success must be verified from
   the exact main run, separately from local and physical-device acceptance.

`android-ci.yml` owns this path; dependency submission stays separate. Standard
Ubuntu x64 runners and existing GitHub secrets suffice. Legacy local-delivery
helpers/tests remain as compatibility history, not an active release path.

Version order: release:major/minor/patch labels; then Release-Bump body override;
then breaking conventional title/body (major), feat title (minor), otherwise patch.
Bump the highest existing vX.Y.Z tag; v0.1.0 applies only without semantic history.
Line counts are not a SemVer signal. Keep `## Release notes` concrete: features,
fixes and meaningful runtime upgrades; main publishes that section. Routine
Dependabot updates stay one weekly Gradle/Actions roll-up unless isolation is needed.

## Parallel work and research

Default to one sequential session for a feature's schema/UI/backup chain. Separate
sessions suit independent slices whose shared dependencies are already merged.
Give each the root router, current status and relevant spec, not an entire chat.
Coordinate shell registration/build includes and shared status rows; do not blindly
append competing dated updates. Open-ended toolchain/history/pattern research can
be delegated when the active environment permits agents; known single-file lookups
stay inline. Session-level restrictions take precedence over this option.
