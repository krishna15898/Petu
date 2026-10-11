# Release workflow rules

Start at root `AGENTS.md`; [SDLC](../docs/super-app/SDLC.md) owns the local
development/release loop. Current owner policy replaces hosted app builds/tests
and Actions artifact promotion with local verification and direct Releases.

- `android-ci.yml` is manually invoked signing/publication only. Standard
  `ubuntu-24.04` with JDK 17 and Android build-tools 36.0.0 signs a previously
  staged unsigned APK. No Gradle app build/tests, upload/download-artifact actions,
  paid larger runners, paid cache services or automatic main/PR app jobs.
- Preserve existing production signing identity. Read signing secrets only through
  configured environment bindings; never print them, retrieve them through GitHub's
  API, commit them or generate a replacement key to work around missing values.
- Before the secret-bearing signing job, verify `production-apk-signing` requires
  the repository owner's review, disables administrator bypass and permits the exact
  dispatch branch. A separate read-only policy job fails if this protection is absent.
  The signing job uses that environment; branch code receives production secrets
  only after owner approval. Environment administration is an owner/settings task,
  not something YAML creates or proves. Never weaken this gate to enable a dispatch.
- Require an exact source SHA, draft Release, approved manifest checksum, matching
  unsigned APK checksum/package/version, all retained local verification, production
  certificate match and a version code above already published deliveries.
  Verify signed bytes after Release upload before making the draft visible.
- Unmerged source must remain explicitly labelled as a prerelease. Stable source
  must already be merged main. Do not merge or manufacture `verify-pr` success.
  Existing branch-protection settings are a separate owner/admin operation.
- Do not overwrite Releases/assets or delete prior artifacts/history to solve quota.
  Signing still uses an Actions runner when local secure bindings are unavailable;
  report that scope honestly. Never describe signing success as hosted app tests.
- Retain all shipped-module unit tests locally, preflight, debug/androidTest source
  compilation, release R8, actual packaged JNI/navigation/version checks and lint.
  Run `python3 -m unittest discover -s .github/scripts -p 'test_*.py'`, validate
  workflow YAML/embedded shell and use actionlint after helper/workflow changes.
- The independent dependency-submission workflow may resolve/submit the graph
  without app builds/tests. Use configuration-cache-disabled fresh resolution and
  read-only shared Gradle restoration. Keep the optional setup action's encrypted
  state separate from its default keystore. The owner chooses per-job/local caching;
  do not request an encryption secret again.
- Archived candidate-promotion helpers remain for compatibility/regression history;
  they are not active delivery or authority to revive hosted builds.
- GitHub managed dependency submission, spending controls and required checks are
  repository settings. Never claim a source edit changed them.
