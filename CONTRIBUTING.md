# Contributing to Petu

Petu is a personal project, so keep process light. Read `AGENTS.md` before changing
code; it contains the actual module, CI, documentation, and PR rules.

For code changes:

1. Branch from the latest `main`.
2. Keep feature logic inside its owning `:feature:*` module.
3. Before committing/pushing code, run `bash scripts/preflight.sh` (fast compile-only gate).
   To make this automatic for source/build changes, run `bash scripts/install-git-hooks.sh`
   once; it installs a local pre-commit hook that invokes the same preflight.
4. Pass the full local unit/helper, debug/androidTest compilation, release/R8,
   package and lint gates in [TESTING.md](TESTING.md) before a batched push.
   Preflight is early feedback, not a replacement for these checks. Ready PR CI
   builds APKs and checks packaged contracts only; all tests and lint stay local.
   After an authorized merge, main signs and publishes the retained PR APK without
   rebuilding it.
5. Keep the PR's **Release notes** section concrete and user-facing; those bullets are
   published directly in the next semantic GitHub Release.
6. Update the relevant living docs in the same PR when behavior or architecture changes.
7. Call out any physical-device verification that CI cannot perform.

Do not include API keys, release keystores, personal notification contents, exported
backups, or other private user data in commits, fixtures, issues, or logs.
