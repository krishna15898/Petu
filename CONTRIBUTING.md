# Contributing to Petu

Petu is a personal project, so keep process light. Read `AGENTS.md` before changing
code; it contains the actual module, CI, documentation, and PR rules.

For code changes:

1. Branch from the latest `main`.
2. Keep feature logic inside its owning `:feature:*` module.
3. Run or rely on CI for `verifyModuleBoundaries lintDebug testDebugUnitTest`.
4. Update the relevant living docs in the same PR when behavior or architecture changes.
5. Call out any physical-device verification that CI cannot perform.

Do not include API keys, release keystores, personal notification contents, exported
backups, or other private user data in commits, fixtures, issues, or logs.
