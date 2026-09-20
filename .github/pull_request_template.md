## What changed

<!-- Short user-visible/architectural summary. -->

## Release impact

Semantic versioning is automatic from the PR title:
- `feat:` → minor
- `type!:` / `BREAKING CHANGE:` → major
- fixes/refactors/docs/tests/build/dependency work → patch

When the semantic impact differs from the title-derived default, either add a
`release:major`, `release:minor`, or `release:patch` label, or uncomment one
override line below.

<!-- Release-Bump: major -->
<!-- Release-Bump: minor -->
<!-- Release-Bump: patch -->

## Verification

- [ ] `verifyModuleBoundaries`, lint, unit tests, and required APK build are green in CI.
- [ ] Room schema/migration changes include regression coverage.
- [ ] Relevant living docs/ADR/PROGRESS entries are updated in this PR.
- [ ] No secrets, private notification text, backups, or personal test data were committed.

## Device checks

<!-- List only checks CI cannot perform; write "None" when not needed. -->
