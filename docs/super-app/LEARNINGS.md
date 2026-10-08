# SDLC / Workflow Learnings

## Strict configuration cache and dependency submission routing (2026-10-07)

The old root checks failed strict configuration caching with three Project/script
serialization problems. Typed build-logic tasks now declare source and dependency
inputs and avoid execution-time Project access. TestKit covers cached new unsafe
source/placeholders and invalidation for forbidden core, feature and miniapp edges.

Local guard graph: first successful store **6s**, repeated reuse **757ms**.
Version-generation/manifest graph: first **3s**, reused **978ms** while changing CI
version from 81001/9.1.1 to 81002/9.1.2; both variants' BuildConfig and manifests
contain the new values. These are small local graph timings, not a hosted speedup.
Local preflight passes in **1m58s**. All **344 Android/build-logic tests** pass;
the full unit graph takes **1m28s** initially and **1s** on reuse with outputs
already up to date. Baked-input edits invalidate the configuration and update
BuildConfig. Full latest-head CI and actual cross-run hosted reuse remain separate
evidence; unchanged task outputs also affect these local timings.

AGP 9.3 wires BuildConfig versions to variant output properties, so lazy environment
providers retain exact APK versioning without reconfiguring for every run number.
Artifact metadata checks reject stale debug/release versions. Baked-input changes
still invalidate configuration; encryption-key/input fingerprints namespace hosted
state. External setup-gradle does not persist project configuration automatically,
so a separate open-source cache pair is used only with a dedicated AES secret.
Configuration-time build-logic outputs and its workspace state accompany the model;
a fresh-checkout simulation otherwise invalidated `processResources` inputs.
Reports/test results are excluded from this adjunct.
Gradle's default decryption key sits under `caches/<version>/cc-keystore`; exclude it
from Gradle-home uploads and never upload project state with that default key.
The integration cannot inspect repository secrets (403); owner setup may be needed.

The replacement dependency workflow submits all-module graphs only on main
build/dependency-input changes or manual dispatch. It resolves dependencies without
compiling/testing and uses `--no-configuration-cache`: the collector does not generate
a graph when a cached configuration is loaded. Managed submission remains a distinct
setting. Automatic approval review rejected disabling it before a replacement is
established; no setting was changed. Establish the replacement, then obtain explicit
approval for switching off the managed workflow. Existing graph/alerts are retained.


## Parallel verification and local-only lint (2026-10-07)

Owner preference: hosted CI runs unit tests and builds, with lint available only
locally through `bash scripts/lint.sh`. Two parallel Android jobs feed the existing
required `verify-pr`; its shell gate rejects failed, cancelled, skipped and missing
results. APK compilation and R8 share a runner, preserving unsigned candidate
promotion. All modules remain covered. The separate hosted preflight invocation is
removed; its production/unit/androidTest compilation is covered by the new graphs.

APK builds are the only Gradle cache writer. Unit tests also cache Robolectric's
Maven runtime jars, which live outside Gradle's cache. Shared setup remains on
standard hosted x64 with one external open-source cache provider. Extra job setup
and overlapping compilation may increase total runner minutes, so elapsed time and
consumed minutes must both be measured before adding more shards.

Baseline: [PR #126 run 37515648711](https://github.com/krishna15898/Petu/actions/runs/37515648711)
took **20m22s**: preflight **3m29s**, combined debug/tests/lint/R8 **15m34s**,
Gradle cache restore **23s**, save **32s**.

First new hosted result: [PR #127 run 37613619044](https://github.com/krishna15898/Petu/actions/runs/37613619044),
implementation head `a24834c5`, passed in **8m41s** from the parallel jobs' start
through the required aggregate's completion. Unit job **2m46s** (Gradle **2m02s**),
APK job **8m35s** (Gradle **6m53s**), aggregate **4s**; summed verification runner
time **11m25s**. APK setup took **53s**, Gradle cache save **34s**. Workflow dispatch
latency/queue time and the separate managed dependency job are excluded from that
sum. Source/cache states differ from #126, so this is an observed comparison,
not a controlled attribution or guaranteed speedup.

The separate managed dependency submission took **3m25s** on this revision; its
settings were not changed. Unit tests finish well before APK/R8, so additional test
shards would not shorten this run's critical path. Splitting debug and release is
the next build-time experiment; first compare its duplicate setup/compilation cost.
Robolectric runtime cache populates only when uncached tests download jars.

## Cloud test cache under a writable directory (2026-10-06)

Robolectric 4.16.1 creates its download lock under Java's `user.home`; the cloud
machine's `/home/agent` is read-only. Setting `maven.repo.local` alone cannot fix
that lock. An external Gradle init script now sets both properties only for Test
tasks, using `/workspace/.petu-cache/robolectric-home` and `robolectric-maven`,
with the official Maven Central URL and existing TLS/checksum verification.
The reusable onboarding configuration retains this setup outside the repository.

After the cloud environment restart restored GitHub and dependency access, local
preflight and 199 AI/Finance/Nutrition/Period tests passed without failures or skips.
This establishes local development readiness; hosted verification and phone checks
remain separate requirements. No hosted speed improvement was measured.

## Hosted return: live-state and hidden-module audit (2026-09-30)

**Current branch:** PR #118 already selects `ubuntu-24.04`, ignores the old
`PETU_RUNNER` variable, combines verification/release in one workspace, uses
external Gradle caching, and verifies candidate provenance before promotion.
Root agent instructions and the Petu playbook now match that checked-in policy.

**Observed blocker:** run [36778599071](https://github.com/krishna15898/Petu/actions/runs/36778599071)
failed before execution (`runner_id=0`, `steps=[]`); the managed dependency
submission failed the same way. One failed-job retry also allocated no runner.
The workflow is configured for hosted execution; no new timing improvement can
be measured until account/runner availability permits execution.

**Measured historical context:** hosted PR #111 ran 27m38s (Gradle 27m00s),
PR #113 20m20s (Gradle 19m46s), and #111 promotion 23s without rebuilding.
These are baselines, not a measured speedup for the unmerged redesign.

**Hidden modules:** Todo/Notes/Investments still ship 114 production Kotlin files
and eight test files, contribute backup domains, and register routes/workers.
Removing production dependencies would omit their data from future exports.
Keep checks; measure unchanged-task cache reuse before considering dependency-aware
lint/tests or separating optional UI from retained data/backup components.

**Cache limits:** PR merge-ref caches are reusable by that PR, not arbitrary PRs
or main. The existing manual main verification can seed a shared baseline after
the new workflow merges. App version inputs also limit cache reuse:
`GITHUB_RUN_NUMBER` changes on new runs (a failed-job retry keeps its run number),
and planned semantic version changes invalidate app/R8 inputs.

## Codespaces fallback for Android builds when hosted Actions quota is exhausted (2026-09-23)

**Change:** added a checked-in Codespaces dev container that installs JDK 17 plus the
project's Android 36 SDK/build-tools and keeps both the Android SDK and
`GRADLE_USER_HOME` under `/workspaces/.petu-cache`. `scripts/codespaces-verify.sh`
reproduces preflight, full `verify`, release/R8, and route-keep checks. The release
helper builds an exact detached release commit, signs it with the existing release
credentials, and can publish the GitHub Release.

**Why:** hosted jobs can fail before runner allocation when the private repo's monthly
Actions allowance is exhausted. Persistent SDK and Gradle caches avoid re-downloading
the Android toolchain and dependency graph on every emergency build.

**Impact:** the first usable Petu Codespace is a 4-core / 15 GiB machine. After
the dependency/toolchain cache warmed, compile preflight fell to roughly **37-39s**
with 482-483 of 485 tasks already up-to-date. The same environment now also supports
a repository-level self-hosted Actions runner so Petu can reuse the normal workflow,
repository secrets, artifacts, and release logic when hosted minutes are exhausted.

**Quota note:** hosted Actions minutes and Codespaces are separate. As of 2026-09 a
GitHub Free personal account includes 120 Codespaces core-hours/month and 15 GB-month
storage; a 4-core machine therefore consumes four of those hours per wall-clock hour.
Keep the Codespace stopped when idle and retain the persistent Gradle/SDK cache.

**Auth gotcha:** Codespaces injects an integration-scoped GitHub token that can clone,
push, and use ordinary repository APIs but cannot perform repository-admin runner
registration or write Actions variables. The first self-hosted runner registration
therefore needs the short-lived token from Settings > Actions > Runners > New
self-hosted runner; repository variable `PETU_RUNNER=codespace` is set via the
Actions Variables UI. The helper intentionally prompts for the registration token
without echoing it.

## CI: compile preflight + writable same-repo PR cache (2026-09-21)

**Baseline:** PR #111's successful run #401 spent **26m59s** inside
`./gradlew verify :app:assembleRelease` (1,582 actionable tasks; 300 restored from
cache). The setup-gradle summary also showed the PR cache was **read-only**, so work
produced by one PR iteration could not be persisted for the next push. The release
tail alone had roughly a 4m22s resource-shrink/R8 gap after release lint metadata,
so waiting for the full gate is a poor place to discover a missing constructor
argument.

**Change:** add a root `preflight` task that compiles production, unit-test, and
androidTest sources plus the cheap module-boundary/source-hygiene checks.
`scripts/preflight.sh` exposes the same gate locally and
`scripts/install-git-hooks.sh` can install it as a source/build-only pre-commit
hook. Same-repository PRs now explicitly allow setup-gradle cache writes; fork PRs
remain read-only.

The old single PR job serialized debug lint/tests and the release/R8 tail on one
runner. PR verification is now split into **two parallel jobs**: `verify-debug`
(preflight + full debug/lint/unit-test gate, the sole PR cache writer) and
`release-candidate` (release/R8 + reusable candidate, cache read-only). A tiny
final `verify-pr` aggregator preserves the existing required-check name and fails
unless both halves are green. This spends some extra runner CPU to reduce wall-clock
latency without dropping a check.

**Measured context:** PR #111's post-merge promotion reused the candidate and took
only about **19 seconds**, so the CD/publish side is already cheap; the meaningful
latency target is the ~27-minute pre-merge verification.

**Expected impact:** compile/signature mistakes fail materially earlier, repeated PR
pushes can reuse outputs that were previously thrown away, and the first successful
PR run should approach the slower of debug verification vs release/R8 rather than
their combined tail. Record actual parallel-job and second-run wall times once this
PR has green runs.

**Next safe candidates to measure rather than guess:** (1) configuration cache after
making the root custom verification tasks configuration-cache-safe; (2)
dependency-aware changed-module lint/test selection only if an impact graph can
prove no affected downstream module is skipped.

## Release notes: PR body is the release source (2026-09-21)

GitHub's generated notes reduced a one-PR release such as v2.10.4 to the PR title,
which hid the actual features, bug fixes, and runtime upgrades. PRs now have an
explicit `## Release notes` section. The merge workflow publishes those concrete
bullets into the semantic `v*` release and falls back to the PR's What changed /
Summary sections when authors leave Release notes blank. The release body also links
the source PR and tag-to-tag changelog.

## CI: semantic release on merge + one Dependabot roll-up

**What:** Merged PR promotion now creates the semantic `vX.Y.Z` tag and GitHub
Release directly from the already-verified release candidate. PR CI resolves the
planned version before building; merge promotion recomputes it and refuses artifact
reuse if another release changed the expected tag in the meantime. GitHub-generated
release notes start from the most recently published release tag, while the next
version number still bumps from the highest semantic `vX.Y.Z` tag. This keeps notes
focused even when an older semantic tag predates newer legacy `build-*` releases.

Dependabot now uses one weekly multi-ecosystem group for all Gradle and GitHub
Actions version updates instead of separate PRs per dependency/ecosystem.

**Why:** #99 correctly removed the duplicate post-merge Gradle build, but it also
changed merged-main delivery from GitHub Releases to Actions artifacts only. That
made installable builds harder to find. Semantic release creation belongs in the
cheap promotion step; it does not require rebuilding.

**Version rule:** explicit `release:major|minor|patch` labels override; otherwise
breaking conventional commits are major, `feat:` is minor, and maintenance/fixes
are patch. Semantic impact wins over raw diff size.

**Expected impact:** normal merges retain the no-duplicate-build path while restoring
a discoverable GitHub Release. Dependabot should collapse routine version-update
noise from many PRs to one scheduled roll-up PR.

## CI: verify once, promote the exact candidate after merge (#99)

**What:** PR CI now tests the synthetic GitHub merge ref and builds both debug and
the unsigned release/R8 candidate. It records the candidate's Git tree + SHA-256.
On PR merge, the workflow downloads that successful PR artifact, compares its tree
to final `main`, signs it with the release key and publishes it. If the trees do
not match—or the change was pushed directly to `main`—the workflow automatically
falls back to a full verification/release build.

**Why:** The old workflow paid the Android compile/R8 cost before review and then
again after merge even when the merged source tree was exactly what CI had already
validated. Gradle cache helps but does not make the second build free and it creates
a second opportunity for environment drift.

**Safety invariant:** artifact reuse is allowed only on exact Git-tree equality and
successful artifact checksum verification. Signing material remains post-merge
only. Never replace that comparison with "same PR number" or "same branch head."

**Impact:** expected normal-merge savings are approximately one full post-merge
Gradle verification/build invocation. Record measured before/after wall-clock data
once #99 itself has a successful verification + promotion run.


A running log of improvements made to *how* this project gets built — CI/build
performance, dev-loop workflow, tooling — as opposed to `PROGRESS.md` (what
mini-app/phase work has landed) or `AGENTS.md` (standing rules to follow going
forward). Keep entries short: what changed, why, and the measured impact if
there is one. Newest entries at the top.

## Shared-expense retries must be idempotent ledger operations

**What:** Reworked same-Wi-Fi expense splitting so allocation is committed to the
sender's ledger together with durable per-recipient outbox rows *before* attempting
network delivery. Transfer IDs are stable and receiver receipts are committed in
the same transaction as the receiver's expense.

**Why:** Treating “send to peer, then reduce my transaction” as one UI action hides
a distributed-systems failure window: the recipient may commit while the ACK is
lost, leaving the sender at the full amount; generating a new ID on retry can then
duplicate the recipient. Persisting intent + amount allocation first turns retries
into replay-safe delivery rather than re-running business logic.

**Rule going forward:** any cross-device mutation must have (1) a stable operation
ID, (2) local durable intent before I/O, (3) receiver-side idempotency/receipt, and
(4) retries that never recalculate money.

## CI: parallel execution + build cache + combined gradlew invocation (#25)

**What:** Combined `lintDebug` + `testDebugUnitTest` (+ `assembleDebug` on
main-only pushes) into one `./gradlew` invocation instead of three separate
ones; turned on `org.gradle.parallel` and `org.gradle.caching` in
`gradle.properties` (both previously off/commented out); gated
`assembleDebug` (and the GitHub Release publish it feeds) to push-to-main
only, since nothing installs a PR-only debug build.

**Why:** CI is the only build oracle for this project — there's no local
Android SDK in the agent sandbox, so every check has to round-trip through
GitHub Actions. CI wall-clock time directly *is* dev-loop time here.

**Impact (measured from actual run data, not estimated):**
- Baseline PR run (#24, [run 29524062706](https://github.com/krishna15898/Petu/actions/runs/29524062706/job/87707911564)):
  **5m55s total**, Lint step alone 4m26s (76% of the run) — three separate
  sequential `./gradlew` invocations, no parallel, no cache.
- After #25 ([run 29525388039](https://github.com/krishna15898/Petu/actions/runs/29525388039/job/87716914812)):
  **4m30s total** for a normal PR push (lint+test combined; assemble now
  skipped entirely) — **~24% faster**, with no check dropped or scoped down
  (same lint severity, same test suite).
- The saving splits into two independent effects: an intermediate commit that
  still ran all three tasks combined (parallel+cache, no gating yet) took
  5m06s vs the 5m55s baseline — about **44s from parallel+cache+single-
  invocation alone**, same work. Gating `assembleDebug` off PR pushes then
  saved a further **~36s** on top of that.
- Caveat: the build cache was cold for both post-change data points (it was
  turned on in the very commit that produced the first one), so steady-state
  savings on later PRs that only touch 1–2 modules should be larger than
  this once the cache has more history behind it.

## Rebase onto latest `main` before pushing/opening a PR

**What happened:** Started P5.3 on a branch cut right after PR #24 merged.
By the time P5.3's work was ready to push, PR #25 (the CI speedup above) had
merged in the meantime — the branch was 3 commits behind `main` without
anyone noticing until `git log`/`git rev-list --left-right --count
HEAD...origin/main` was actually checked. Both branches had touched
`PROGRESS.md`, which produced a real (small, easily resolved) merge conflict
on rebase.

**Lesson:** Before pushing a branch that's been open for more than a trivial
amount of time — especially one that touches a living doc like
`PROGRESS.md`, which every PR tends to touch — fetch and check the branch's
standing relative to `origin/main` first (`git rev-list --left-right --count
HEAD...origin/main`), and rebase if it's behind. Catches doc-merge conflicts
and stale-base issues before they show up as a confusing PR diff or, worse,
get silently resolved wrong.

### 2026-10-07: save Actions minutes by batching before review readiness

The owner's usage snapshot shows 883 Linux minutes used by October 7. Default to
draft/local work, resolve current-main conflicts and run local checks before one
reviewable push; mark ready only then. Returning to draft now cancels the older PR
run through concurrency without allocating Android jobs. The superseded/conflicted
run 37642880231 was cancelled while integrating merged PR #128. This is a process
change; no numerical savings are claimed yet. Compare summed runner-minutes as well
as elapsed time before adding test shards or other parallel work. The first filtered
dependency submission (37643042077) passed, but old managed submissions still run
until the separately approved repository-setting switch is completed.

### 2026-10-07: remove three retired feature build graphs

Owner approval now removes Todo, Notes and Net Worth rather than hiding them.
The Android project count falls from 18 to 15, and local preflight requests 408
tasks instead of 492. No retained-module tests are disabled. Its 25s local run
uses a different cache/source state from older runs and is not proof of hosted
minute savings. Upgrade cleanup and old-backup compatibility are verified in
regressions. All 331 retained-module/build-logic tests, seven-module local lint,
25 CI-helper tests and workflow validation pass; final hosted timing remains to be measured. The old managed submission
disable API returned 422 even after explicit approval; its separate owner/admin UI
control still needs changing, while the filtered main replacement has passed.

### 2026-10-07: failure gates must survive process death

An in-memory pause is not fail-fast across Android process death: a periodic worker
can recreate the service and retry. Nearby session/probe failure gates now persist
in device-local preferences and reset only from explicit Retry; unrelated new peers
stay eligible. Network-specific pause/error state is deliberately excluded from
portable backups. HTTP clients without `expectSuccess` require an explicit status
check before response-body decoding; create/update/delete Fitbit 401 paths expire
the token without replaying the failed operation. Precisely deleting retired Room
stores must include orphan WAL/SHM/journal sidecars and retired DataStore scratch
files, while leaving retained stores and backup archives intact.

### 2026-10-07: measure test execution separately from compilation

Merged PR #126's final unit job 112892402891 took 9m34s: setup 37s, Robolectric
restore 2s, Gradle invocation 8m41s and cleanup/cache writes about 9s. Android test
markers begin only near the final two minutes, overlapping compilation. Its 394
Gradle tasks executed 305 and restored 89 from cache. Module parallelism was already
enabled with two workers on the private-repo standard runner. This is not a
10-minute pure test suite and Actions shards would duplicate compilation. A bounded
two-fork Android-test setting uses the same runner/worker budget; TestKit remains
serial. XML counts/suite-duration summaries add evidence without another test run.
Local preflight plus all 335 tests pass with strict configuration caching in 1m17s
(compiled outputs already up to date; tests exercised with two forks and build-cache
restoration disabled). This is not comparable to hosted compilation. The first
hosted measurement remains pending; no numerical speedup is promised.
