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

After each app change, follow the [local emulator check](../../TESTING.md#local-emulator-prerequisite)
and [functional testing](FUNCTIONAL-TESTING.md) before reporting completion or
pushing. Broad shared/runtime changes require the whole-app smoke matrix.
Production-screen fixtures can provide earlier feedback. Record actual passes
and blocked checks separately.

## Drafts, CI budget and review

Keep work local or in draft while developing. Complete scoped changes together,
resolve main conflicts, then pass the full retained local verification before
pushing a completed batch and marking the PR ready. Never use hosted CI to discover
routine failures that can be caught locally. For later review fixes, verify locally
before each batched push. Return to draft before further planned development.

Ready PRs targeting `main` run `Android CI` APK builds automatically on open,
synchronization, reopen and readiness. When a stacked PR merges into another PR's
branch, the updated PR targeting `main` builds the combined changes. The owner
separately approves the exact commit on `main` for a signed GitHub release.
Draft PRs skip Android jobs; returning to draft cancels
obsolete verification. Labels do not start or cancel CI. Explicit manual dispatch
can verify APKs too. The release dispatch promotes the retained PR APK without
running Gradle or compiling any APK. Superseded PR runs cancel. GitHub runs one
approved publication job at a time. A new pending publication job can replace an
earlier pending job.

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
Use standard Ubuntu x64 runners. Every build ships without AI provider keys.
Google authorization uses package/certificate registration; no provider or OAuth
credential is a compiled CI input.
Owner-controlled same-repository producers remain required for promotion. PR jobs
never receive production signing credentials.

After owner approval, CI validates source/input fingerprints and the exact successful PR
artifact, signs with the existing production key and publishes a signed Release.
The main job never rebuilds a missing or stale candidate. PR jobs cannot publish.
Retain candidate artifacts for three days; use an owner manual run from main with
`pr_number` to refresh a candidate when necessary. No unsigned Release staging is
used. Local passes, hosted builds and signing are
separate evidence. Existing branch protection is an owner/admin setting; restoring
CI does not authorize a merge.

Poll review comments/unresolved threads after pushes and while review/CI runs. Fix
relevant findings, verify and resolve satisfied threads; repeat until no actionable
comments remain. Save reusable accepted feedback in its owning guide/spec. If a
comment conflicts with saved instructions, ask the owner which to choose and
continue independent work while waiting.

## Repository review

Run the [Petu specialist review](../../tools/review/README.md) with your AI agent
on the current diff before opening or updating a ready PR. Use the PR's target
branch for stacked work. Revisit affected areas after fixes and confirm coverage
on the current head before merging. Record findings and gaps as advisory review
evidence. Android CI provides separate build evidence. GitHub Actions runs
deterministic verification and readiness checks.

For PR-linked Android CI runs the read-only Petu readiness workflow provides
a snapshot in its Actions summary. Run `python3 tools/review/cli.py readiness --pr NUMBER` from a trusted local
checkout before landing. Check unresolved feedback, local device evidence and
the expiry of the current owner candidate. Investigate unknowns and refresh
expired candidates using the procedure below. Confirm published bytes after
merge with `python3 tools/review/cli.py release vX.Y.Z` using a fetched release
tag and Android build tools. Keep GitHub and Play acceptance separate.

### Release incident response

Pause further rollout if a release is unsafe. Record the version, distribution
channel, synthetic reproduction and relevant error category privately. Verify
the published certificate, checksum and source, then identify the last known
good behavior. Prefer a forward fix with an increased version code and a test
that upgrades a copy of the affected schema. Do not downgrade a live database,
delete user data, replace signing keys or retarget an existing tag. Verify on
the affected distribution channel before resuming rollout with owner approval.

Use redacted support reports and aggregate Play crash and ANR counts by version
for triage. Never collect raw prompts, health or spending records, notification
content, credentials, backups or user identifiers. Keep blocked checks separate
from confirmed regressions. No new telemetry SDK is required.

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

## Test a pull request on your phone

**Before replacing an old Petu Dev or Preview install**, save an encrypted backup
outside the app, verify you can access it and keep the backup password. Android
rejects updates signed by a different key. Uninstall only the old test edition
after securing its data, install the new Dev build and restore the backup.
Leave production Petu installed. The retired key remains in Git history, so
stop accepting updates signed by it. The same warning applies to old debug builds.

1. Review the exact source commit, including its build scripts. Only the owner
   should run **Actions → Petu Dev APK → Run workflow**. Select **main** as
   the workflow branch. Paste the reviewed 40-character commit SHA in the input
   or leave it blank to build main. Update older PRs with the signing changes first.
   Never run untrusted contributions through this workflow.
2. Open the run on your phone while signed in to GitHub. Tap **Download Petu Dev**
   in the summary within three days. Use only this signed APK.
3. Install it and use test data. New runs with the same Dev key can update this
   install. For nearby sharing, use Petu Dev on both phones.

Petu Dev (`com.mrperfectlyfine.petu.preview`) installs alongside Petu and uses
Release shrinking. Records, permissions and automatic backup filenames are
separate. Local Debug and Dev builds use the Android Gradle plugin's local
debug key. Keep local Dev installs on a separate emulator to avoid signer conflicts.
Use the regular release procedure and Play testing for production candidates.

### Set up the private Petu Dev key

The owner creates a dedicated key once on a trusted computer with JDK 17.
Keep it separate from the Play upload and GitHub release keys. Use a new
password when prompted. Save it in a password manager and verify a separate
encrypted backup of the keystore.

```sh
umask 077
keytool -genkeypair -storetype PKCS12 -keystore "$HOME/petu-dev.p12" \
  -alias petu-dev -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=Petu Dev"
keytool -list -v -keystore "$HOME/petu-dev.p12" -alias petu-dev
```

In **Settings → Environments**, create `petu-dev-signing`. Restrict deployments
to the selected branch `main` only, with no tags. Protect main and review
workflow changes before enabling signing. If restrictions are unavailable,
leave signing disabled. Never put these secrets at repository scope.

Set the environment variable `DEV_CERT_SHA256` to the SHA-256 fingerprint
from the listing. Only copy the hex digits and optional separators. With the
GitHub CLI authenticated as owner, set the two environment secrets directly
from the trusted computer. Type the same password at the second prompt.

```sh
base64 < "$HOME/petu-dev.p12" | tr -d '\n' | gh secret set DEV_KEYSTORE_BASE64 --env petu-dev-signing --repo krishna15898/Petu
gh secret set DEV_KEYSTORE_PASSWORD --env petu-dev-signing --repo krishna15898/Petu
```

The build job runs Gradle without signing secrets. A separate runner uses
main's signing script, checks the unsigned APK and verifies the signer before
upload. Missing credentials stop the job. Verify the first download with
`apksigner verify --print-certs` and compare its SHA-256 with the local listing.
Check Android OAuth clients and Android API restrictions for the retired
certificate. Register a new certificate only for services the test app needs.

### Distribute an independent fork

Assign your fork its own Android application ID in [the app build file](../../app/build.gradle.kts)
and sign releases with your own key. Use a unique URI scheme for each fork edition.
Keep the `petuLinkScheme` manifest placeholder aligned with
[`PetuInstallation`](../../core/common/src/main/java/com/mrperfectlyfine/petu/core/common/PetuInstallation.kt).
If you distribute your own Dev build, update the Dev package lookup there too.

Set a distinct automatic backup filename stem and Nearby Wi-Fi service type in
`PetuInstallation`. Set a distinct Bluetooth discovery UUID for each edition in
[`NearbyBluetooth.kt`](../../core/sharing/src/main/java/com/mrperfectlyfine/petu/core/sharing/domain/NearbyBluetooth.kt).
Give each edition a distinct NFC application identifier (AID). Change
`petu_nfc_aid` in the [standard resources](../../core/sharing/src/main/res/values/petu_nfc.xml)
and the [Dev override](../../app/src/dev/res/values/petu_nfc.xml). Both the NFC reader
and the receiving service use that value.
When enabling an integration that registers Android apps, register your fork's
application ID and signing certificate with that provider.

Check that the official app and your fork can install side by side. Open each
edition's People link, test automatic backups in a shared test folder, and verify
Nearby delivery between two installations of your fork. Verify that official
Petu and your fork stay out of each other's Nearby results. On NFC-capable
phones, check that a tap works within one edition and that tapping the other
edition exchanges no profile or queued data.

## Release procedure

To verify credentials without releasing, first confirm all four secrets
(`KEYSTORE_BASE64`, `RELEASE_KEY_ALIAS`, `RELEASE_STORE_PASSWORD`,
`RELEASE_KEY_PASSWORD`) exist in the owner-reviewed, main-only
`github-apk-signing` environment. Missing names can fall back to repository
secrets. The owner runs **Actions → Check APK signer** on `main` and approves
the job after reviewing the workflow. It checks the production certificate
and signs a random challenge in memory. It publishes nothing. Keep these
secrets only in the environment.

The normal delivery path is local verification → ready PR hosted checks and
review → authorized merge → owner approval → signed Release.
For PRs that must remain ineligible for release, keep the `release:skip` label.
Normal PR verification still runs. Local-only unsigned Release staging is retired.

1. Run all retained unit/helper tests, affected integrations/device acceptance,
   production/unit/androidTest compilation, R8, lint and package checks locally.
   Push the verified batch. Ready PR CI builds debug/release APKs and validates them.
2. An owner-triggered same-repository run compiles only public OAuth configuration
   and retains its key-free unsigned release APK plus provenance as a required artifact.
   Version and version code are fixed by this candidate. The main signing job uses the production signing keys.
   The version code is 1000 plus the workflow run number, above old local deliveries.
   Before merging, confirm that `verify-pr` succeeded for the current PR revision
   and that the matching candidate artifact is still available.
3. To approve a production release, open **Actions → Android CI → Run workflow**
   on `main`. Enter the full merged commit SHA in **approve_release_sha** and
   leave **pr_number** empty. Approve the release before merging another PR.
   Only the repository owner's account can start or rerun publication.
   Main selects the exact successful owner-built PR/head
   candidate with matching source-tree/input fingerprints and intact bytes. Skip
   an obsolete release if newer main has different build inputs. Reject
   stale versions, expired/missing artifacts or changed public configuration before signing.
   Main does not run Gradle or compile a fallback. Refresh the PR candidate before
   merging when needed; explicit manual dispatch from main accepts `pr_number` for
   owner-built Dependabot/recovery candidates. Artifacts expire after three days.
4. Main binds the stable tag to the exact merged source, validates actual APK
   package/version and JNI contracts, then signs with the existing production key.
   Record both candidate run/tested merge and actual merged-source provenance.
   Never generate a replacement key, uninstall/clear data or retarget a tag.
5. Create the final draft through the explicit repository API and keep its returned
   ID. Upload only `petu-release.apk`, `signed-build.json` and `SHA256SUMS`; fetch by
   ID and download/verify bytes/certificate before publishing. Avoid immediate
   release-list lookup after creation. Report safely redacted API errors; preserve
   partial drafts/tags rather than overwrite them. No unsigned Release is published.

`android-ci.yml` owns this path; dependency submission stays separate. Standard
Ubuntu x64 runners and existing GitHub secrets suffice. Legacy local-delivery
helpers/tests remain as compatibility history, not an active release path.

Version order: release:major/minor/patch labels; then Release-Bump body override;
then breaking conventional title/body (major), feat title (minor), otherwise patch.
Resolve the version during candidate build from the highest existing vX.Y.Z tag;
v0.1.0 applies only without semantic history. Changed release-bump intent requires
a fresh candidate; main keeps the version already compiled into the APK.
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
