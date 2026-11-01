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

Ready PRs run `Android CI` automatically on open, synchronization, reopen
and readiness. Draft PRs skip Android jobs; returning to draft cancels obsolete
verification. Explicit reruns use the existing Actions run; labels do not start or
cancel it. Main pushes and manual dispatch also verify. Hosted jobs retain every shipped-module unit test, debug and
androidTest compilation, release R8, lint, JNI/navigation/version checks, and source
guards. The `verify-pr` aggregate requires both unit and build jobs to succeed;
skipped, failed or cancelled work cannot satisfy it. Superseded PR runs are cancelled;
main runs serialize so publication is not interrupted.

[Workflow rules](../../.github/AGENTS.md) own the implementation. Keep build caching
and strict Gradle configuration caching; incompatibilities must fail. Hosted checks
use standard Ubuntu x64 runners and empty provider keys, without paid API calls,
signing secrets, APK publication or success-artifact uploads. Device UI and Markdown
link checks stay local. Local verification is mandatory even when hosted minutes
are available; the monthly allowance reset does not change the workflow rules.

After a verified merge to main, CI builds with the existing owner provider inputs,
signs with the existing production key and publishes a signed semantic Release.
PR verification cannot publish or access production secrets. Restoring CI does not
authorize merging the PR. Existing branch protection is a separate owner/admin
setting; verify latest-head hosted results before claiming CI success.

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

1. Verify locally and push the completed batch. The ready PR runs every retained
   unit/helper test, debug/androidTest compilation, release R8, lint and packaged
   JNI/navigation/version checks. Device/visual and link checks remain local.
2. Resolve Codex review findings and verify the latest PR head. Main pushes repeat
   hosted verification. Only a successful main verification unlocks publication;
   direct pushes without a merged PR and documentation-only merges do not release.
3. CI resolves a stable semantic tag from the merged PR and builds with the existing
   Fitbit/Gemini/OpenAI/Claude GitHub build secrets. No paid live calls are tests.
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
