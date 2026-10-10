# CI and release workflow rules

This owns workflow implementation rules. Start at root `AGENTS.md`; use
`docs/super-app/SDLC.md` for the development loop.
Historical measurements live in the [Notion project](https://app.notion.com/p/3f3c522b1f6881aeb585d5f404fbe6c9).

- Standard GitHub-hosted Linux x64 (`ubuntu-24.04`) is the active Actions runner.
  The old Actions variable is intentionally ignored; changing it must not silently
  reactivate a phone runner. Existing Codespaces/Termux scripts are manual fallback
  tooling, not active CI routing. Do not use paid larger runners or a paid cache
  provider without explicit owner approval. The owner wants no paid overage.
- PR review runs debug and release APK builds only, including minified contract
  checks. Run the complete unit gate locally before pushing app changes.
  `verify-pr` requires APK success and an intentionally skipped unit job on PRs;
  manual verification requires both jobs to succeed. Unexpected skips fail the gate.
  Main runs unit tests before signing/publishing, including candidate promotion.
  Lint is local only: `bash scripts/lint.sh`; no hosted lintDebug or implicit release
  lintVital. All shipped-module tests and production/androidTest compilation remain
  covered locally; manual CI and main fallback also compile androidTest sources.
  Avoid redundant serial preflight/configuration and measure both elapsed time and
  total runner minutes when adding more jobs.
- Keep the unit gate on one runner/compile graph. `petu.unitTestForks=2` permits
  two Android test JVMs within the existing two-worker budget; local default and
  included-build TestKit stay at one fork. The XML summary is reporting only, not
  another test run. `TESTING.md` is documentation-only for build planning; Markdown
  inside shipped assets remains a build input. Measure before adding Actions shards.
- Todo, Notes and Net Worth/Investments were removed by explicit owner decision.
  Verify all remaining 15 Android modules; do not restore old build
  edges/route checks from historical docs or drop tests from retained modules.
- Start agent-authored work as draft/local, finish the planned changes and resolve
  main conflicts, run local preflight/useful tests, then push a single batch and always
  mark ready for Codex review. Batch compatible review fixes before adding `ci:run`
  to start verification. Return to draft before more planned development.
  Do not create paid runs for status polling or every local edit.
- PR runs are cancellable. Only a `labeled` event adding `ci:run` to a ready PR
  starts the APK job, after Codex review fixes are complete. Readiness, synchronization
  and draft conversion cancel older runs without Android jobs. Unrelated labels
  neither allocate Android jobs nor cancel active verification.
  Keeping `ci:run` on a PR does not enable CI on every push; remove/re-add it for
  explicit final verification. The intentional PR unit skip is policy; a skipped APK
  job never establishes latest-head success.
  A documentation-only PR still completes the required check cheaply; unknown impact means full checking.
  Do not use a global `**/*.md` ignore: Markdown may be a packaged application asset.
- `push: main` alone owns post-merge promotion and direct-push verification. Do not
  restore a second `pull_request: closed` build or an automatic duplicate tag build.
  Main publication must not be cancelled midway through. Rapid consecutive main
  pushes are still subject to GitHub's one-pending concurrency behavior.
- Promote only a successful same-repository PR workflow for the exact PR head, with
  matching build-source fingerprint, planned version, baked-input fingerprint and
  APK checksum. Reject unknown formats and never execute files from an artifact.
  An absent, expired, stale, failed or untrusted candidate means a full cached build.
  Only main receives signing credentials. Do not overwrite a published release on retry.
- Use `gradle/actions/setup-gradle` with `cache-provider: external` plus the declared
  open-source `actions/cache` restore/save pair. Do not also enable setup-java caching,
  silently opt into enhanced/commercial caching, or disable Gradle's build cache.
  APK builds are the sole Gradle cache writer; unit tests separately cache Robolectric
  runtime jars. Forks do not write cache state; PR caches are not automatically shared
  across PRs. Shared JDK/SDK/Gradle setup lives in `.github/actions/setup-android`.
- The owner currently chooses per-job configuration caching without adding an
  encryption secret. Do not request that setup again unless the owner revisits it.
- Configuration caching is strict and enabled locally/per job. Cross-run project
  state uses a separate encrypted cache per job/graph, only when the dedicated
  `GRADLE_ENCRYPTION_KEY` secret is available. Key/baked-input rotation changes its
  namespace. Exclude `**/cc-keystore/**` from Gradle-home uploads; never persist
  encrypted project state with its default decryption key. Missing secret/forks
  skip persistent project-state caching, not verification.
- `.github/workflows/dependency-submission.yml` submits all-module dependency graphs
  on main dependency/build-input changes or manual dispatch, without builds/tests
  or configuration-cache reuse. It only reads the shared Gradle cache. The managed
  automatic workflow is a separate repository setting: replacement YAML cannot
  restrict it. Verify replacement activation before requesting its disablement.
- Retain reusable candidates for seven days, debug APKs for one, failure reports for
  two, direct-main APKs for three. Published GitHub Releases retain merge APKs, so
  avoid a second month-long Actions copy. APK compression is zero (already compressed).
- Run `python3 -m unittest discover -s .github/scripts -p 'test_*.py' -v` before pushing
  workflow/helper edits. Validate YAML and embedded shell. Android CI remains the
  final build oracle; do not claim a measured speedup without comparable hosted runs.
- GitHub's managed Automatic Dependency Submission and account spending controls are
  outside workflow YAML. Never claim to have changed them through a source commit.
