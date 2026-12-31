# Testing Petu

Keep one regression per distinct behavior at the lowest layer that can prove it.
Reuse an existing case before adding another. Cover success, invalid input and
failure/recovery boundaries; do not duplicate the same assertions across layers.
Run affected checks while developing, then the complete unit gate locally before
pushing app changes. App compilation, the full retained unit gate, lint and APK/R8
builds pass locally first. All test execution and lint stay local; ready PR CI
builds APKs and checks packaged contracts only. After a merge, the owner can
approve the exact main commit for release. That workflow validates, signs and
publishes the retained PR candidate without rebuilding it.
Use controllable schedulers/executors for asynchronous framework tests; a short
wall-clock deadline should not decide correctness on a cold runner. Fix timing
flakiness rather than adding test retries.

Count reports only for modules included in the current Gradle build. Reused
workspaces may contain ignored reports from retired modules; those reports are
historical evidence, not tests executed by the current verification.

## Commands

| Purpose | Command |
| --- | --- |
| Focused development | `./gradlew :feature:finance:testDebugUnitTest --tests '*AnalysisRulesTest'` (replace module/class) |
| Complete unit gate | `./gradlew ciUnitTest -Ppetu.unitTestForks=2 --max-workers=2` |
| APK / Android test-source / release gate | `./gradlew ciBuild :app:assembleRelease` |
| CI helper changes only | `python3 -m unittest discover -s .github/scripts -p 'test_*.py'` and `actionlint` |
| Git hook installer changes | `python3 scripts/test_install_git_hooks.py` and `bash -n scripts/install-git-hooks.sh` |
| All-module lint | `bash scripts/lint.sh` (or the changed module's `lintDebug`) |
| Kotlin formatting | `python3 scripts/format_kotlin.py` checks added files in the Git diff against HEAD. Pass repository-relative source or Gradle script paths to check individual files. |
| Minified local-runtime JNI contracts | `python3 .github/scripts/ci_support.py check-jni` after `:app:assembleRelease` |
| Native 16 KB ELF alignment | `python3 .github/scripts/verify_native_alignment.py <artifact.apk-or.aab>`; ZIP alignment and 16 KB device loading are separate checks |

For local formatting, install ktlint once from the repository root. The script
checks the Maven Central SHA-256 before running the JAR with Java 17.

```sh
mkdir -p .gradle
curl -fSLo .gradle/ktlint-cli-1.8.0-all.jar https://repo.maven.apache.org/maven2/com/pinterest/ktlint/ktlint-cli/1.8.0/ktlint-cli-1.8.0-all.jar
```

Stage new files or pass their paths explicitly. Add `--apply` to write
corrections, review the diff, then stage the result. The existing
`verifySourceHygiene` gate continues to check Kotlin sources across modules.

The compile-only `bash scripts/preflight.sh` hook is early feedback. Unit tests already compile their dependencies. Android test sources
compile in local preflight and complete local delivery verification. Device UI tests and
Markdown link checks stay local.

## Review and evidence

Run `python3 -m unittest discover -s tools/review/tests` for the local reviewer.
The complete local gate records evidence under Git's private directory. Use
`python3 tools/review/cli.py verification` to obtain the current PR text.
[Review tooling](tools/review/README.md) covers scoped checks, synthetic
two-device assertions and matched screenshot comparisons. Keep human inspection
and physical-device results separate from automated evidence.

## Minimum automated coverage

These are coverage areas, not additional suites to run alongside `ciUnitTest`.

| Area | Distinct invariants to keep covered |
| --- | --- |
| Spends | Relevant capture / dedupe; amount, direction, merchant digits and dates; reusable format/prompt rules and applied revisions; filters; live analysis updates preserve unsaved edits. |
| Nutrition | Typed nutrient normalization and totals; text/photo/voice inputs; notification routing by saved status; local meal deletion is immediate while bounded Google Health cleanup stays durable and independent. |
| Period | Cycle/date boundaries, predictions, symptom persistence and history formatting. |
| Durable analysis | Pinned model/generation; pending/running/success/failure; stale result rejection after retry/delete/import; cancellation; one failed attempt, explicit retry only. |
| AI / credentials | Routing and capabilities; malformed JSON/stream completion; quota/auth guidance; PKCE/OIDC/callback checks; grant rotation, revocation and account isolation; Google Health account/scope verification, native token renewal without API replay, canonical resource ownership, JSON/operation responses, unknown-create guards and legacy ID/backup migration. |
| Backup / persistence | Historical Room migrations; export/import records, rules, photos and split history; large recent history beyond 4 MiB without dropping records; inline v2 and streamed v3 payload compatibility; record path/size/hash/JSON rejection before mutation; large rollback/restart recovery; automatic encrypted replacement retains the previous backup until success; excluded credentials; retired-store cleanup preserves retained data. |
| Nearby sharing | Allocation totals; approved/pinned peers; version/digest/replay checks; failed deliveries and discovery stay paused across restart; unrelated new work remains eligible. |
| Runtime / shell / build | Download resumption/checksums, process-bitness compatibility and coroutine ABI regression; registry/provider choices; user-key preservation and legacy-seed removal; cached source/module guards detect changed inputs; CI candidate source/version/input validation. |

Use fake clocks, network/storage responses and synthetic credentials. No live LLM,
Google Health requests or paid tokens in unit tests. New durable state needs one owning
round-trip/migration case; a second identical backup test adds no coverage.

## Local emulator prerequisite

After every app change, use the Android emulator and ADB from the CLI to install
and launch the current debug APK. Exercise the affected flow with synthetic data,
capture screenshots and open them to inspect the affected screen and nearby UI
for unintended changes. Check navigation, keyboard and saved results when affected.
Complete this check before reporting the app change done or pushing it.
Documentation/tooling-only changes without app impact are exempt. Record any
emulator, screenshot or integration check that could not run as blocked.

Scroll the complete page/sheet and inner scroll regions before judging visibility.
Content below the initial viewport is not inherently missing/clipped. Include the
relevant scrolled state and compare screenshots at matching scroll positions.

UI PR descriptions must embed comparable before/after screenshots: same data,
device/window, theme and font scale; name the emulator/API and tested flow. Include
menus/dialogs, keyboard and narrow/large-font states when affected. Use small images
with synthetic records, uploaded directly into the PR description; no Notion galleries. Never commit
screenshots or project progress to Git. Native Robolectric/Roborazzi fixtures are optional fast
feedback before the required emulator run. Both stay local; no extra Actions job.
Follow the reusable [functional-testing guide](docs/super-app/FUNCTIONAL-TESTING.md)
for setup, whole-app smoke selection and result reporting.
See [cloud UI testing](docs/super-app/CLOUD-UI-TESTING.md) for the verified method
and the distinction between fixtures and a running Android app.

## Phone checks — only for affected behavior

- Capture/edit a spend, reuse its rule on a different amount, dismiss the keyboard
  with Back, and check dates/filters plus large-font layout.
- Background a meal/spend analysis; exercise failure and explicit Retry, notification
  navigation and deletion confirmation. Successful details must show saved values.
- Export fixture data, restore on a fresh test installation, and compare retained
  records/rules/photos/splits. Reconnect excluded credentials explicitly.
- Exercise real browser/provider/Google Health login, cancellation, expiry and plan errors
  when those paths change. Mocks do not prove account eligibility or live access.
- For sharing changes, use two devices on Wi-Fi: approval, duplicate delivery,
  disconnect/restart and explicit Retry. For Period UI changes, check date selection
  and saved symptoms. Record unavailable device checks as unverified.

## Build budget

The complete local delivery gate retains every shipped module's unit tests,
debug/androidTest compilation, release R8, JNI/navigation/version checks and local
lint. Use `bash scripts/codespaces-verify.sh` with the SDK/JDK environment configured,
from the exact source checkout. Do not run native
model engines concurrently with memory-heavy Gradle work.

All unit, helper, integration, instrumentation and device tests run locally only;
lint and Markdown links stay local too. Keep every retained test. Run the full local
gate before a batched push/readiness; use the emulator/device acceptance procedure
for affected integrations and report unavailable live checks explicitly.

`verify-pr` builds debug and release R8 APKs only on ready PRs and explicit manual
dispatch, with source/module guards and packaged JNI/navigation/version checks.
Main merges skip this job entirely.
It does not compile androidTest sources, execute tests or run lint. Drafts skip
Android work, and superseded PR runs cancel. The single `verify-pr` job builds
APKs. Local test requirements remain unchanged.

Every build ships without AI provider keys. Owner-triggered same-repository PR
candidates use credential-free Google package/certificate registration and retain the unsigned
release APK plus provenance for three days. Fork/unapproved builds cannot supply
production candidates. Signing keys stay on main.

The owner manually approves the exact merged SHA with `approve_release_sha`.
The publication job validates the retained candidate and signs with the production
certificate. The `release:skip` label keeps a merged PR ineligible for publication.
Missing or expired candidates, changed source/defaults and stale versions require
an explicit candidate refresh. An owner manual run from main accepts `pr_number` for refresh
or Dependabot builds. Candidate version codes are 1000 plus the workflow run number. Signed Releases contain no unsigned staging assets. Local test passes,
hosted build success and signing success are different evidence; report each
accurately. Preserve strict configuration caching and build caching.

Security-review context: [docs/threat-model.md](docs/threat-model.md).

### Explicit Google Health account acceptance

In a local checkout, set `GOOGLE_HEALTH_ENABLED` in the Google Health Debug
source set and build Debug. Register the installed `com.mrperfectlyfine.petu`
package/certificate in the enabled Google Health project and connect a test
account in Settings. On that local phone,
use a dedicated test device with matching debug/androidTest signatures; keep any
installed production app and its data intact. Opt in explicitly:

```bash
adb shell am instrument -w -e class com.mrperfectlyfine.petu.GoogleHealthLiveIntegrationTest -e googleHealthLive true com.mrperfectlyfine.petu.test/androidx.test.runner.AndroidJUnitRunner
```

This check uses the real native grant, creates one temporary meal, reads back its
name/calories, replaces it, verifies the old resource is absent, then verifies
background deletion remotely. Cleanup touches only its test records. Unconfirmed
uploads remain available for review. The test is skipped without the explicit
argument; ordinary local gates compile it, and hosted CI never executes it. A
passing MockEngine/Room test is protocol evidence, not live Google acceptance.
