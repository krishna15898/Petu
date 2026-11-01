# Actions workflow rules

Start at root `AGENTS.md`; [SDLC](../docs/super-app/SDLC.md) owns the development,
review and release loop. Full local verification passes before pushing a completed
batch. Ready PRs then run hosted verification; verified merges publish signed APKs.

- `verify-pr` runs only on ready PRs and explicit manual dispatch, never main pushes.
  Main pushes run only `publish-main`; it has no dependency on the skipped PR job.
  Skip drafts and cancel superseded PR runs, including returning to draft. Main runs serialize
  without cancelling publication. Explicit reruns use the existing Actions run;
  labels do not start or cancel verification.
- Run all unit/helper/integration/device tests, lint and androidTest compilation
  locally only; retain every existing test. Hosted jobs build debug/release R8 APKs
  with source guards and packaged JNI/navigation/version checks. `verify-pr`
  requires a successful APK build; skipped, failed or cancelled builds cannot pass.
  Do not add hosted test or lint jobs to this build-only workflow.
- PR verification uses read-only repository permissions and empty provider keys.
  Never use `pull_request_target` or give PR code production credentials. Test the
  merge result. Use one APK-build runner, which also owns shared Gradle cache writes.
  Cross-run configuration state requires dedicated encryption; never cache its
  default keystore. Strict configuration caching fails on incompatibility.
- `publish-main` requires a main push in the owner repository, an exact SHA checkout
  and a merged PR with changed build inputs. Build only the production release APK
  there, then validate it before signing; do not repeat PR debug/release verification.
  A failed production build must stop signing and publication. Main-only build
  steps use the existing Fitbit/Gemini/OpenAI/Claude secrets. Signing secrets reach
  only the signing step after the main APK has passed its contracts. No paid API
  calls are verification. Never print or retrieve secret values through GitHub's API.
- Use the existing production signing identity and check its certificate, APK
  package/version, alignment and packaged JNI. Version codes exceed all previously
  signed deliveries, including local prereleases. Never uninstall/clear data,
  generate a new key, overwrite a Release/tag or forge `verify-pr` success.
- Stable tags derive from the merged PR's semantic version rules. Reserve the
  exact tag/source during release planning, before the long production build, and
  check it again before signing/creation/publication. Fail early on tag/API write
  rejection; never overwrite an existing tag or silently retarget to newer main.
  Upload only the
  signed APK, checksum and signed provenance to a final draft; download and verify
  before publishing. No unsigned Release staging, PR publication, automatic tag
  builds, Actions APK artifact promotion, paid larger runners or paid cache service.
  Leave partial signed drafts unpublished on failure; inspect rather than overwrite.
  Use explicit repository API endpoints and structured JSON for release mutations.
  Report HTTP status and GitHub rejection details with configured credentials/URLs
  redacted; keep secret-bearing signer commands behind the generic output guard.
- Local staging/manual signing dispatch is retired. Legacy delivery helpers/tests
  remain for compatibility history; do not invoke them for the active pipeline.
- Run `python3 -m unittest discover -s .github/scripts -p 'test_*.py'`, validate
  workflow YAML/embedded shell and use actionlint after helper/workflow changes.
- Dependency submission remains separate: fresh resolution without configuration
  cache and read-only shared Gradle restoration. Keep optional encrypted state
  separate from its default keystore; do not request an encryption secret again.
- GitHub managed dependency submission, spending controls and required checks are
  repository settings. Never claim source edits changed them. Verify latest-head
  hosted results before claiming success; no merge is authorized by CI green.
