## What changed

<!-- Short user-visible/architectural summary. -->

## Release impact

Semantic versioning is automatic from the PR title:
- `feat:` → minor
- `type!:` / `BREAKING CHANGE:` → major
- fixes/refactors/docs/tests/build/dependency work → patch

Add a `release:major`, `release:minor`, or `release:patch` label only when the
semantic impact differs from the title-derived default.

## Verification

- [ ] `verifyModuleBoundaries`, lint, unit tests, and required APK build are green in CI.
- [ ] Room schema/migration changes include regression coverage.
- [ ] Relevant living docs/ADR/PROGRESS entries are updated in this PR.
- [ ] No secrets, private notification text, backups, or personal test data were committed.

## Device checks

<!-- List only checks CI cannot perform; write "None" when not needed. -->
