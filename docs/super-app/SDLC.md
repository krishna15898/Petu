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

After review fixes, run the complete retained local verification and exact-source
APK/R8 delivery gate. The owner chooses local builds and direct Releases; historical
mandatory `ci:run`, hosted app jobs and artifact promotion are superseded. Return
to draft before further planned development and mark the completed batch ready.
Preserve the review loop. Do not forge hosted checks or drop unit coverage.

[Workflow rules](../../.github/AGENTS.md) own the signing-only Actions implementation.
Lint/link checks and app tests/builds stay local. Strict Gradle configuration caching
must fail on incompatibility. Keep build caching; do not run memory-heavy native
model engines and Gradle concurrently. Existing branch protection may still require
a historical check; only the owner/admin can reconcile that setting. No merge is
authorized by local verification or release publication.

Poll review comments/unresolved threads after pushes and while review/CI runs. Fix
relevant findings, verify and resolve satisfied threads; repeat until no actionable
comments remain. Save reusable accepted feedback in its owning guide/spec. If a
comment conflicts with saved instructions, ask the owner which to choose and
continue independent work while waiting.

## Failure diagnosis and environment limits

Own routine compilation/test/lint/R8 failures: inspect the actual failing report and
fix the root cause. Exact-source local verification is the current build gate; an
older green run does not verify newer source. Local passes are not "hosted CI green."
A seconds-long job with no steps, runner_id 0 and no logs did not execute the repo;
investigate Actions/account/runner allocation rather than changing app code.

Signing-only Actions uses standard ubuntu-24.04 x64. Codespaces core-hours and hosted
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

App builds/tests run locally and APKs publish directly to GitHub Releases.
Use the existing production key/certificate so updates preserve installed app data.
Never uninstall/clear data to overcome a signature conflict, generate a new key,
retrieve GitHub secret values, delete old artifacts or overwrite a release.

1. Inspect live main/PR/releases, preserve existing changes and commit the coherent
   source. Choose an explicit tag/version code above all published deliveries.
   Unmerged source uses `vX.Y.Z-rc.PR.N`; stable tags use already merged main.
2. Securely supply the existing owner build inputs through ignored `0600`
   `local.properties`, including Fitbit/Gemini/OpenAI/Claude. No paid live calls are
   part of verification. Signing credentials are separate and never baked.
3. Verify/download the current stable APK as a certificate/version baseline. Run
   `bash scripts/local-release.sh SOURCE_SHA TAG VERSION_CODE BASELINE_TAG BASELINE_APK OUTPUT_DIRECTORY`.
   It creates an owned detached worktree and performs all helpers, preflight,
   retained units, debug/androidTest compilation, release/R8, lint, JNI/navigation
   and version checks. Output stays outside the source checkout.
4. From the exact source checkout, stage with
   `python3 .github/scripts/release_delivery.py draft --directory OUTPUT_DIRECTORY --notes-file NOTES_FILE`.
   The helper creates `petu-staging-TAG` as a private draft containing the unsigned
   APK, manifest and unit XML, then downloads them again and verifies hashes.
   This staging draft is preserved and never published or deleted. Preserve the printed manifest SHA256.
5. With local secure signing bindings, use `release_delivery.py publish-local`
   with the final `--tag`, `--source` and `--manifest-sha`. Otherwise manually dispatch
   the reviewed `android-ci.yml` from `main` with `release_tag`,
   `source_sha` and `manifest_sha256`. This uses an Actions runner for signing only,
   the existing four GitHub signing secrets, and no Actions artifact storage.
   The owner-only workflow executes signer/verifier code from its literal reviewed
   immutable commit pin, and checks out candidate source separately as evidence.
   Candidate helpers never execute with production secrets. Candidate branch/tag
   workflow YAML is not trusted by the signer pin: never dispatch it for signing.
   Workflow changes must be reviewed and merged before future signing; source
   SHA inputs may still identify unmerged candidates. Do not merge without owner
   authorization or dispatch candidate YAML to bypass this requirement. Review pin updates
   before dispatch and retain `signer_source_sha` in the signed manifest. This also
   works before merge without introducing branch-controlled secret execution.
   The helper's optional protected-environment mode instead requires configured
   `production-apk-signing`: owner reviewer, no admin bypass and exact allowed
   branch. Environment names alone are not protection; integration tokens may lack
   administration permission. Never weaken its checks or merge to bypass a blocker.
6. The signer revalidates source/draft/baseline/versions, checks actual APK JNI
   contracts, signs, verifies the production certificate and uploads directly to
   a separate final draft. It downloads and checks signed bytes/checksum evidence
   before publishing that final Release, with one signed APK and no unsigned APK.
   A failed or partially uploaded draft stays draft; inspect rather than overwrite.
   Deliver `petu-release.apk`, `SHA256SUMS` and `signed-build.json`.

The old `codespaces-release.sh` now forwards to the explicit local staging helper;
it has no stale default version/PR. Releases distinguish local app verification from
signing-run success and physical acceptance. Dependency submission remains separate.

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
