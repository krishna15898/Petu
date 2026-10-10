# Testing Petu

Keep one regression per distinct behavior at the lowest layer that can prove it.
Reuse an existing case before adding another. Cover success, invalid input and
failure/recovery boundaries; do not duplicate the same assertions across layers.
Run affected checks while developing, then the complete unit gate locally before
pushing app changes. PR CI builds APKs only; main and manual CI retain the unit gate.
Use controllable schedulers/executors for asynchronous framework tests; a short
wall-clock deadline should not decide correctness on a cold runner. Fix timing
flakiness rather than adding test retries.

## Commands

| Purpose | Command |
| --- | --- |
| Focused development | `./gradlew :feature:finance:testDebugUnitTest --tests '*AnalysisRulesTest'` (replace module/class) |
| Complete unit gate | `./gradlew ciUnitTest -Ppetu.unitTestForks=2 --max-workers=2` |
| APK / Android test-source / release gate | `./gradlew ciBuild :app:assembleRelease` |
| CI helper changes only | `python3 -m unittest discover -s .github/scripts -p 'test_*.py'` and `actionlint` |
| Local lint only | `bash scripts/lint.sh` (or the changed module's `lintDebug`) |
| Minified local-runtime JNI contracts | `python3 .github/scripts/ci_support.py check-jni` after `:app:assembleRelease` |

The compile-only `bash scripts/preflight.sh` hook is early feedback, not another
CI job. Unit tests already compile their dependencies; do not run them again inside
the APK job. Android test sources compile in local preflight, manual verification
and main fallback; PR CI builds only debug and release APKs. Device UI tests and
Markdown link checks stay local.

## Minimum automated coverage

These are coverage areas, not additional suites to run alongside `ciUnitTest`.

| Area | Distinct invariants to keep covered |
| --- | --- |
| Spends | Relevant capture / dedupe; amount, direction, merchant digits and dates; reusable format/prompt rules and applied revisions; filters; live analysis updates preserve unsaved edits. |
| Nutrition | Typed nutrient normalization and totals; text/photo/voice inputs; notification routing by saved status; failed synced-meal deletion retains its retry handle. |
| Period | Cycle/date boundaries, predictions, symptom persistence and history formatting. |
| Durable analysis | Pinned model/generation; pending/running/success/failure; stale result rejection after retry/delete/import; cancellation; one failed attempt, explicit retry only. |
| AI / credentials | Routing and capabilities; malformed JSON/stream completion; quota/auth guidance; PKCE/OIDC/callback checks; grant rotation, revocation and account isolation; Fitbit 401 expiry without replay. |
| Backup / persistence | Historical Room migrations; export/import records, rules, photos and split history; password/tamper rejection; bounded/path-safe import and rollback; excluded credentials; retired-store cleanup preserves retained data. |
| Nearby sharing | Allocation totals; approved/pinned peers; version/digest/replay checks; failed deliveries and discovery stay paused across restart; unrelated new work remains eligible. |
| Runtime / shell / build | Download bounds/checksums and coroutine ABI regression; registry/provider choices; cached source/module guards detect changed inputs; CI candidate source/version/input validation. |

Use fake clocks, network/storage responses and synthetic credentials. No live LLM,
Fitbit requests or paid tokens in unit tests. New durable state needs one owning
round-trip/migration case; a second identical backup test adds no coverage.

## Local emulator prerequisite

Before pushing app changes, build/install the current debug APK in a local Android
emulator and exercise the affected flow with synthetic data. Check navigation,
input/keyboard and the saved result when affected. Documentation/tooling-only
changes without app impact are exempt. Record an unavailable emulator or external
integration as blocked rather than claiming the check passed.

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
- Exercise real browser/provider/Fitbit login, cancellation, expiry and plan errors
  when those paths change. Mocks do not prove account eligibility or live access.
- For sharing changes, use two devices on Wi-Fi: approval, duplicate delivery,
  disconnect/restart and explicit Retry. For Period UI changes, check date selection
  and saved symptoms. Record unavailable device checks as unverified.

## CI budget

One unit runner runs modules concurrently and permits two Android test JVMs within
the shared two-worker budget. Local default is one fork; TestKit remains serial.
Manual verification uses a separate APK runner. PR review allocates only the APK
runner; main checks units before signing a promoted candidate or building a fallback.
Test reports print counts and suite durations; summed suite time is not elapsed time. Compare both elapsed and total runner-minutes before
adding Actions shards: each extra runner repeats setup and dependency compilation.

Security-review context: [docs/threat-model.md](docs/threat-model.md).
