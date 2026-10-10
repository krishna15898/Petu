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

Keep work local or in draft while developing. Complete all scoped changes together,
resolve main conflicts and verify locally, then push one batch and always mark the
PR ready for review. Readiness starts Codex review, not expensive Android CI.
Poll its comments, address actionable findings locally and push compatible fixes
together. Resolve satisfied threads and check for further findings before CI.

After review fixes and affected local checks are complete, add `ci:run` to the ready
PR to start Android CI on the latest head. For another verification, remove and
re-add that label after finishing the new review batch. Merely keeping the label on
a PR does not run CI on pushes. Readiness and pushes cancel older PR runs without
allocating Android runners; unrelated labels do neither. Return to draft before
further planned development; always mark ready after the batch. Never cancel main publication
midway. Poll comments without creating CI runs. A skipped workflow is not completed
verification: require an actual successful latest-head APK job before landing and
record the complete local unit-test result for that source.

[CI rules](../../.github/AGENTS.md) own triggers, cache ownership and exact candidate
promotion. PR review builds APKs only; aggregate `verify-pr` requires successful
APK verification and an intentionally skipped unit job. Full units run locally before
push, in manual verification, and on main before release publication, including
candidate promotion. Manual verification requires both hosted jobs.
Lint/link checking stays local. Preserve all shipped-module coverage. Measure both
elapsed time and summed runner-minutes before adding test shards. Strict Gradle
configuration caching must fail on incompatibility, not warn it away. The owner
chooses per-job caching for now; do not ask again for an encryption secret.

Poll review comments/unresolved threads after pushes and while review/CI runs. Fix
relevant findings, verify and resolve satisfied threads; repeat until no actionable
comments remain. Save reusable accepted feedback in its owning guide/spec. If a
comment conflicts with saved instructions, ask the owner which to choose and
continue independent work while waiting.

## Failure diagnosis and environment limits

Own routine compilation/test/lint/R8 failures: inspect the actual failing report and
fix the root cause. Latest-head CI is the final hosted gate; an older green run does
not verify a newer head. Local compilation is valid local evidence, not "CI green."
A seconds-long job with no steps, runner_id 0 and no logs did not execute the repo;
investigate Actions/account/runner allocation rather than changing app code.

Standard hosted ubuntu-24.04 x64 is active. PETU_RUNNER no longer selects a runner.
Codespaces/Oracle helpers are manual fallbacks. Codespaces core-hours and hosted
minutes are separate allowances; stop idle resources and retain writable SDK/Gradle
caches. Integration tokens may not change repository admin/billing settings; never
print secrets or claim YAML changed a managed workflow setting. Owner approval to
disable old managed dependency submission exists, but its API returned 422; that
owner-only UI setting remains outstanding.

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

Normal non-documentation merges to main create releases. CI builds the planned
semantic version on the synthetic merge and promotes exact candidate bytes only
when producer/head, build-source/version/baked-input fingerprints and APK checksum
match; otherwise perform the full cached fallback. Never execute artifact content
or overwrite a published release on retry. Only main receives signing credentials.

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
