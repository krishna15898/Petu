# Actions workflow rules

Start at root `AGENTS.md`; [SDLC](../docs/super-app/SDLC.md) owns local verification,
review and releases. Test locally first, build the APK on the PR, then promote that
same compiled candidate after merge. Main must never compile a fallback APK.

- `verify-pr` builds debug/release R8 APKs only on ready PRs and explicit manual
  requests. Drafts skip Android work; stale draft events cannot cancel ready builds.
  A separate owner dispatch on main with the exact approved SHA runs
  `publish-main`. The owner must also initiate any rerun. GitHub runs one approved
  publication job at a time. A new pending job can replace an earlier pending job.
  An exact merged PR carrying `release:skip` skips
  release creation and retains normal PR verification.
- All unit/helper/integration/device tests, lint and androidTest compilation remain
  local. Retain every test. Hosted builds check source/module guards and packaged
  JNI/navigation/version contracts; do not add hosted test/lint jobs.
- No build may bundle AI provider credentials. Google authorization uses package/certificate
  registration; no provider or OAuth credential enters compiled inputs. Owner-triggered same-repository builds can supply
  production candidates; forks and unapproved builds cannot. Production signing
  credentials are confined to main's signing step and never enter PR jobs/caches.
- Retain a required candidate artifact for each eligible PR run/attempt for three
  days: unsigned APK plus manifest, no executable helpers. Use unique artifact
  names; never overwrite prior assets. Failed candidate upload fails PR CI.
- The same PR build also assembles the Play AAB. Trusted owner-controlled builds retain
  it separately as `play-bundle-pr-<pr>-<run>-<attempt>` for three days, containing
  only the unsigned bundle and a hash/source/input-bound manifest. It never enters
  APK promotion or an unsigned Release. Upload signing requires the approved Play
  certificate; main still compiles nothing and publishes the signed APK only.
- Candidate provenance binds PR/head, tested merge, workflow/run/attempt, APK hash,
  release version, source-tree fingerprint and provider-input fingerprint. Hosted
  candidate version codes are 1000 plus the workflow run number, above former
  local deliveries. Package/version checks must agree with the actual APK.
- Main reads only successful owner-controlled producers in this repository/workflow.
  Reject expired artifacts, changed inputs/source, tampered bytes, stale versions
  and mismatched PR/head/run metadata. Extract only the two bounded candidate files;
  never execute artifact scripts. Missing/stale candidates fail before signing;
  main never rebuilds them or silently falls back to another artifact/provider.
- Main installs only JDK/signing tools, validates the downloaded APK and signs it
  with the existing production identity. Record producer and merged-source evidence.
  Validate the stable tag/source, certificate, APK identity and uploaded-byte
  readback before publishing only the signed APK, checksum and provenance.
- Use explicit repository API requests and the returned release ID, not an immediate
  release-list lookup. Preserve HTTP rejection details with credentials/URLs redacted.
  Keep secret-bearing signer output guarded. Preserve partial drafts/tags on failure;
  never overwrite or retarget them. Never uninstall/clear app data or replace keys.
- An owner can refresh a candidate through manual dispatch from main with `pr_number`
  (including Dependabot PRs lacking secrets). Refresh before merge when inputs,
  version or base source change. Artifact retention is three days. The owner can
  refresh an expired merged candidate while its source stays current, then rerun
  only the failed publication job.
- Keep strict Gradle configuration caching and one PR cache writer. Cross-run project
  state requires dedicated encryption; never cache its default keystore. No paid
  larger runners, paid cache services or unsigned staging Releases.
- Run `python3 -m unittest discover -s .github/scripts -p 'test_*.py'`, actionlint and
  local link/shell validation for workflow/helper changes. APK artifact promotion is
  active. Local staging remains retired.
- Dependency submission remains separate. Managed workflow/billing/required-check
  settings are administration operations. Verify latest-head CI before claiming
  hosted success; a passing build/release does not authorize merging.

`preview-apk.yml` is a separate manual, read-only build for the selected branch.
It runs as **Petu Dev APK** and retains a debug-signed Petu Dev build for phone testing.
Keep the workflow path stable because Android upgrades use its run number. See [SDLC](../docs/super-app/SDLC.md#test-a-pull-request-on-your-phone).

## Petu review

The separate advisory reviewer may process draft and ready PRs against any base.
Run only trusted main tools. Treat submitted Git objects, model text and artifacts
as untrusted data. Never check out PR content in these jobs, execute it or expose
signing or provider credentials. Only the publisher can update a PR comment.
Keep review independent of Android CI and publication. Run the local reviewer
tests in addition to the workflow checks above when changing it.
