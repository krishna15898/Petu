# CI minutes audit and hosted-runner return — 2026-10-01

## Current policy update — 2026-10-07

The owner now prioritizes faster feedback through parallel unit-test and APK/R8
jobs. This supersedes the audit's older one-workspace and hosted-lint decisions
below; historical findings and timings remain useful context. `verify-pr` is an
aggregate that accepts only successful results from both jobs. All module unit
tests and production/androidTest compilation remain included. Lint, including
release lintVital, runs only via the explicit local `lintLocal` command.

Shared Android setup uses the same standard hosted runners and external Gradle
cache. APK builds alone save Gradle state; unit tests save Robolectric runtime jars
separately. There is no extra planning runner or serial preflight invocation. Main
still promotes only a fully successful workflow's exact verified candidate, with
unchanged source/version/input/checksum checks; fallback runs `verify` plus R8
without lint. Draft/docs handling, signing isolation and retention remain intact.

Baseline hosted PR #126 verification was **20m22s**, including **3m29s** preflight
and **15m34s** combined debug/tests/lint/R8. First parallel hosted
[run 37613619044](https://github.com/krishna15898/Petu/actions/runs/37613619044)
passed: **8m41s elapsed**, **11m25s summed verification runner time** (unit **2m46s**,
APK **8m35s**, aggregate **4s**). APK/R8 Gradle work was **6m53s**; units **2m02s**.
Source/cache states differ, so these observed results are not a controlled benchmark.
The separate managed dependency submission added **3m25s** of job time. Unit tests
are off the critical path; further test sharding should follow measurements rather
than an assumed speedup.

Additional opportunities: compare cold/warm cache restores, keep release metadata
stable before final verification, examine managed dependency submission separately,
and investigate configuration-cache compatibility or dependency-aware test selection
in a separate measured change. Existing cancellation, docs filtering, build caching,
zero-compression APK uploads and exact candidate promotion already save work.

## Actions-minute budget and development batches — 2026-10-07

The owner reports 883 Linux Actions minutes used by October 7. Treat this as the
owner's supplied usage snapshot, not live billing access. Parallel jobs reduce wait
but can repeat setup/compilation and increase total minutes. Do not add more shards
without measuring both totals and elapsed time.

Development defaults to draft PRs or local-only work. Complete a coherent batch,
resolve conflicts with current main, run local preflight and useful tests, then push
once and mark ready. Return to draft/cancel the old PR verification while preparing
another batch. The `converted_to_draft` event shares the PR's concurrency group;
all verification jobs are skipped for that event, so it cancels old runs without
allocating Android runners. Ready PR changes retain full unit/APK/R8 checks and
main's verified-candidate promotion; publishing on main is not cancelled mid-flight.

The filtered dependency replacement merged in PR #128 and its first main run
37643042077 succeeded. The old managed submission still starts extra work even for
draft pushes; workflow YAML cannot change that repository setting. Disabling only
the old managed workflow after explicit approval would remove these duplicate runs
while retaining the filtered dependency graph submission and security alerts.

## Configuration cache and dependency workflow follow-up — 2026-10-07

Strict configuration caching is enabled. Root verification moves to typed build-logic
tasks with declared inputs; cached checks still enforce live source/dependency rules.
Version outputs use lazy providers, updating manifest and BuildConfig together.
CI validates both APK metadata records against its planned code/name before accepting
artifacts. Local graph store/reuse tests pass; no hosted speedup is claimed yet.

Hosted project state is separately cached and AES-encrypted only with the dedicated
`GRADLE_ENCRYPTION_KEY` Actions secret. Each graph/job has its own namespace and
key/baked-input rotation selects a new namespace. Gradle's default `cc-keystore`
is excluded from Gradle-home uploads. Configuration-time build-logic outputs/workspace
state accompany the model; reports/test results are excluded. Missing key/forks keep per-job caching but
never upload configuration state. Secret inspection returned 403 for this integration.

The new `dependency-submission.yml` triggers only for main dependency/build-input
changes or explicit dispatch; all shipped modules remain represented. It resolves
and submits dependencies without compiling/testing or uploading duplicate graph
artifacts, and explicitly disables configuration caching to force graph generation.
Only APK verification writes the shared Gradle-home cache.

The managed automatic submission is still active. Automatic approval review rejected
its disable operation because it is a persistent security-control change and the
replacement is not yet established. The source PR does not claim to change that
setting. After the replacement is ready/merged, request explicit approval for the
switch; verify its state and the first successful replacement submission. Dependency
graph and security alerts are not part of the proposed disable operation.

## Historical scope and status

Baseline: PR #118, branch `fix/split-amount-nutrition-downloads`, commit
`44b9e266b3a75eadeeafbbdcdd3c8595c87cc23c`; default main was
`9183208e55395406f780f2513744a6d28fa30bfe`. This change stays on #118 and preserves
its product work. Source changes affect that PR immediately; default-branch behavior
changes on merge. Old PR revisions retain their old workflow. A rerun uses the old
revision, so push/rebase to adopt the new workflow rather than rerunning a stale one.

The owner reports the monthly 2,000-minute allowance has reset. This audit cannot
read account billing or certify the remaining allowance. It does not alter payment
settings, repository visibility, secrets, paid products, or branch protection.

## Implemented flow

1. **Ready PR / synchronize / reopen:** standard `ubuntu-24.04` x64; one required
   `verify-pr` job. Test the Python release/CI helpers and determine change impact.
   Known documentation-only changes complete this check without Android setup.
2. **Build-relevant PR:** restore Gradle state, JDK 17 / API 36, run `preflight`, then
   run `verify :app:assembleRelease` together, validate all existing R8 route contracts,
   upload an unsigned candidate when release inputs exist, and save successful cache
   state. Fork/Dependabot runs still build/test without baked keys; they cannot
   provide a production candidate. Signing material is never provided to PR jobs.
3. **Push main:** identify the PR actually merged at this SHA, not merely any PR
   associated with the commit. Reuse a verified matching candidate and sign/publish
   without Gradle. If absent, stale, expired, untrusted, or changed, execute the full
   cached gate and sign the newly built unsigned APK. A direct main push gets a
   verified signed Actions artifact, preserving the existing no-auto-semver direct
   push policy. Java/SDK setup also runs for the signing-only path.
4. **Manual dispatch:** full verification without publication, useful for refreshing
   default-branch Gradle state. No scheduled warm builds or extra monthly usage.

The obsolete `PETU_RUNNER` setting is ignored. No Termux libc/GC/AAPT wrappers,
Robolectric os.arch spoofing, third-party ARM SQLite patch, or disabled Conscrypt is
installed on the clean x64 runner. The original hosted test runtime applies.

## Findings and actions

| Finding in the baseline | Action / effect |
|---|---|
| A leftover `PETU_RUNNER=codespace` can route to a stopped phone indefinitely. | All active jobs explicitly select standard hosted x64. Remove the stale variable in Settings for old workflow revisions as well. |
| Hosted PR checks had two independent Android jobs plus an aggregator, repeating checkout, JDK, configuration, dependency transforms and portions of compilation. | One full `verify-pr` workspace; retain fast compile failure isolation, combine later verification and release. This prioritizes runner-minutes over maximum parallel wall-clock speed. |
| Main push and PR-closed both launched workflows after a merge. | Main push owns both promotion and fallback. Removes the extra merge-detection-only runner. |
| The tag job could not trigger: push matched only main, yet its condition required a tag. | Remove the dead third release implementation rather than enabling a duplicate build for every generated tag. |
| Promotion selected the latest named artifact without proving its producer succeeded. | Check successful workflow, trusted repository, exact PR head, producer attempt/run, source, version, baked inputs, and APK checksum. Rebuild on any mismatch. |
| Documentation filtering ignored all Markdown, including potential packaged assets. | Narrow documentation allowlist shared by impact detection and artifact fingerprint; modes, filenames, renames and deletions remain significant. |
| Fallback/direct-main explicitly used `--no-build-cache`. | Keep the build cache enabled; unchanged cached task outputs are allowed, but the complete task graph is still requested. |
| Basic v6 setup-gradle caching uses immutable build-file keys; later source-only pushes need a way to save fresh task outputs. | Explicit open-source cache with source SHA in the key and build/OS/arch/JDK restore prefixes; only successful trusted runs save. No double caching or paid provider. |
| Candidate uploads could fail with `continue-on-error` and force a full post-merge rebuild. | Candidate upload is required when candidate inputs exist; report upload failure honestly. Diagnostic upload/cache failure remains best effort. |
| Reports/schema artifacts were retained on healthy PR runs; APKs were recompressed and duplicated as main artifacts and Releases. | Upload failure reports only; tracked Room schemas stay in Git. Zero-compression APK uploads; shorten retention; retain merge APK only in GitHub Releases. |
| Release-note renderer was tested but orchestration/provenance conditions were not. | Add fast network-free unit tests for impact, producer eligibility, manifest mismatches, malicious ZIP paths, checksums and fail-closed fallback. |
| Draft pushes need not consume full Android minutes. | Skip draft build jobs and trigger on ready_for_review; no reduced checks on review-ready code. |
| Weekly Dependabot updates already use one multi-ecosystem group. | Keep that optimization; do not disable security updates. |

## Disabled mini-apps: why not simply remove them?

`settings.gradle.kts` includes all six feature modules, and `app/build.gradle.kts`
uses `implementation(project(...))` for all six. `visibleInShell=false` affects
navigation/dashboard presentation, not Gradle inclusion or dependency resolution.
The root `preflight` and `verify` tasks discover compile/lint/test tasks across all
subprojects. The application debug and release graphs also pull in these modules.

The hidden modules still do real work:

- Notes and Todo remain registered mini-apps with backup contributors and routes.
- Net Worth is `:feature:investments`. Its manifest is hidden, but it supplies
  `InvestmentsBackupContributor` and registers daily `investments.fd-accrual` work.
- `BackupContributorRegistry.all` deliberately collects contributors from **all**
  registered mini-apps, not only visible ones. Removing the dependencies would omit
  historical hidden-feature data from future exports/restores. Keeping Room files on
  one installation is not enough to preserve export -> reinstall -> import.
- Existing release checks explicitly preserve Todo/Notes/Investments route classes.

**Decision for this change:** do not exclude these modules and do not use `-x test`,
`lint.enabled=false`, `test.enabled=false`, or an unverified active-only build. Cache
reuse already avoids executing eligible unchanged work without losing its checks.
The existing Room/backup tests return to the regular x64 native runtime, not the
phone's modified legacy SQLite runtime.

**Safe follow-up for larger savings:** split each hidden feature into a small shipped
persistence/backup compatibility component and an optional UI/feature component.
Keep the former registered and tested, preserve restore of historical payloads and
existing databases, decide worker cancellation/migration explicitly, update navigation
contracts, then remove only the optional component from the ordinary app dependency
graph and settings. Test restore round trips and re-enablement before shipping.
A separate active-only development profile must not become the only authoritative
release gate for a different, full-featured APK. Three hidden modules out of six does
not imply a 50% saving: shared dependencies and release/R8 dominate parts of the graph.

## Remaining opportunities, ordered by value/risk

1. **Managed Automatic Dependency Submission:** current run history contains
   `dynamic/dependency-graph/auto-submission` alongside Android CI. It is configured
   in repository settings, not the checked-in workflow. Review actual usage and
   whether it successfully submits useful data. If duplicative, disable only automatic
   submission and replace it with a main/build-manifest-filtered submission workflow;
   keep dependency graph, Dependabot alerts and security updates. This change does
   not claim to have changed that setting or that every managed job is billable.
2. **Measure cache economics:** a full Gradle cache snapshot per source commit is
   simple, but repeated multi-GB snapshots can evict useful entries. Inspect hit rate,
   compressed size and restore/save time. If necessary split relatively static
   dependencies from rotating task-output entries. Default-branch caches are visible
   to PRs; one PR's cache is not a shared cache for every other PR or for main.
   A successful manual main run can seed the common baseline when promotion avoids
   all compilation. Do not add scheduled warm-ups without measuring net savings.
3. **Configuration cache:** potentially removes repeated Gradle configuration, but
   root verification closures access project/subproject configuration at execution
   time and release versions/environment are inputs. Refactor to declared inputs and
   test cache reuse/invalidation before enabling. Do not just suppress warnings.
4. **Impact-aware lint/tests:** may avoid unaffected hidden-module checks on isolated
   changes. Needs a reverse project-dependency graph plus conservative fallbacks for
   core, convention plugins, manifests, resources, version catalogs, build scripts,
   schema/backup changes and unknown files. Keep full integration/release validation.
5. **Expensive dependencies / generated code:** benchmark Hilt/KSP, Compose and R8
   by task before changing module boundaries. The multiple Kotlin-plugin classloader
   warning deserves a separate convention-plugin cleanup; do not combine toolchain
   upgrades with this runner switch just to silence it.
6. **Metadata-only changes:** PR title/Release-Bump/labels can change after a candidate
   was built. Main re-resolves the version and rebuilds on mismatch, which is safe but
   can cost minutes. Decide release metadata before the final verification push.
7. **Manual reruns:** use failed-job reruns for transient failures, not entire workflows.
   A failed run does not get promoted. Commit fixes in coherent batches instead of
   repeatedly pushing configuration guesses. Concurrency cancels stale PR runs.

## Quota and storage controls (owner action, not changed by this PR)

Standard private-repository Linux runner minutes draw from the plan allowance.
Parallel jobs consume the **sum** of their runtimes, not just the workflow's wall
clock. Standard runners are intentionally selected; larger runners are not a free
upgrade. The workflow does not prove the account has no paid overage enabled.

Check Billing and licensing -> Budgets and alerts, select the Actions product and
verify a spending budget with **Stop usage when budget limit is reached** if the
requirement remains no payment. Alerts alone are not a hard cap. Keep the cache
storage limit at the included amount; do not raise it automatically. Review artifact
storage separately: existing artifacts are not deleted when minutes reset or when
retention is shortened in this workflow. Seven-day candidates + one-day debug builds
reduce future accumulation, but old 14/30-day artifacts require a separate cleanup
with approval. Never delete the only installable backup/release merely to free space.

## Validation and measurements

Structural changes: hosted PR jobs **3 -> 1**; successful normal merge workflows
**2 -> 1**; duplicated hosted setup chains **2 -> 1**; combined post-preflight Gradle
execution. These are counts from the old/new YAML, not claimed percentage savings.
The old self-hosted path already serialized work, so these counts compare hosted paths.

Historical LEARNINGS reports PR #111's full gate at 26m59s and one successful
candidate promotion around 19 seconds. Those are context, not comparable before/after
measurements for this patch. Recent phone failures/retries are also not a hosted CPU
benchmark. Record the new hosted run, cache status, build-step time, and sum of job
minutes once complete. A cold first hosted run must not be compared directly with a
warm phone/Codespace run. No measured speedup is claimed in this audit yet.

Helper tests and static YAML/shell validation can run without the Android SDK. The
current PR's real hosted Android CI is the final compile/lint/test/R8 oracle. Normal
post-merge signing/promotion additionally requires an actual merge; it is not exercised
by PR verification. Keep default branch/publication state distinct from pushed PR state.

## Primary references checked

- GitHub Actions billing: https://docs.github.com/en/billing/concepts/product-billing/github-actions
- GitHub spending budgets: https://docs.github.com/en/billing/how-tos/set-up-budgets
- Standard hosted runners: https://docs.github.com/en/actions/reference/runners/github-hosted-runners
- Gradle cache providers: https://github.com/gradle/actions/blob/main/docs/setup-gradle.md
- Cache behavior/scope: https://github.com/actions/cache
- Gradle task-output caching: https://docs.gradle.org/current/userguide/build_cache.html
- Artifact compression/retention: https://github.com/actions/upload-artifact
- Managed dependency submission: https://docs.github.com/en/code-security/how-tos/secure-your-supply-chain/secure-your-dependencies/submit-dependencies-automatically

## Live follow-up — 2026-09-30 UTC

The existing hosted redesign was confirmed at branch head `366b12d`, while
`main` remained `9183208`. It already implements the runner switch and minute
optimizations above. Root AGENTS and the Petu playbook were still describing the
legacy variable switch; this follow-up replaces those stale instructions.
No repository variable, billing control, or managed workflow setting was changed.

Run [36778599071](https://github.com/krishna15898/Petu/actions/runs/36778599071)
requested `ubuntu-24.04`, failed in three seconds, and reported `runner_id=0`
and `steps=[]`. Its separate Automatic Dependency Submission run
[36778592690](https://github.com/krishna15898/Petu/actions/runs/36778592690)
failed with the same no-runner evidence. A failed-job retry of the Android run
again allocated no runner. This is a GitHub runner/account blocker, not evidence
of a compile failure. Account allowance/reset status cannot be read here.

| Historical run | Environment | Observed job / build time |
|---|---|---|
| [PR #111 verification](https://github.com/krishna15898/Petu/actions/runs/35579600792) | Hosted | 27m38s job; 27m00s Gradle |
| [PR #113 verification](https://github.com/krishna15898/Petu/actions/runs/35584399472) | Hosted | 20m20s job; 19m46s Gradle |
| [PR #111 promotion](https://github.com/krishna15898/Petu/actions/runs/35582229634) | Hosted | 23s; Gradle fallback skipped |
| [PR #117 verification](https://github.com/krishna15898/Petu/actions/runs/36121342518) | Codespace | Debug 4m16s + release 4m38s + aggregator 8s, sequential |
| [Managed dependency submission](https://github.com/krishna15898/Petu/actions/runs/35586270505) | Hosted | 57s extra job |

The warm Codespace sample is not comparable to a cold hosted run. The managed
submission example shows additional work, not a verified monthly billing total.
New hosted savings remain unmeasured until an actual run completes.

The hidden features contain 114 production Kotlin files (Todo 35, Notes 23,
Investments 56) and eight test files (1, 1, 6). Todo schedules reminder sync every
30 minutes; Investments schedules daily FD accrual. Investments includes a database
migration regression test. Selectively skipping lint/tests can only follow a
conservative dependency-impact implementation, and cannot remove the app's
production compilation requirements. No hidden checks are excluded in this change.

The app's `GITHUB_RUN_NUMBER` version code changes on new workflow runs; failed-job
retries keep that number. New run numbers or semantic versions invalidate app
BuildConfig/dex/R8 inputs even if feature sources are unchanged. Feature task-output
caches can still help. This limits any promise of nearly-free repeated full builds.
