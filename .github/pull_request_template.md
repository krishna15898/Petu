## What changed

<!-- Short user-visible/architectural summary. -->

## Release notes

<!--
Write 3–8 brief, concrete user-facing bullets. Mention features added, bugs fixed,
and meaningful version/runtime upgrades. This section is published into the v*
GitHub Release. Avoid vague bullets like "misc fixes" or repeating only the PR title.
If useful, group bullets under ### Added / ### Fixed / ### Changed.
-->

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

- [ ] Latest-head unit tests, module/source guards and required APK/R8 builds are green in CI.
- [ ] Affected checks from `TESTING.md` passed; lint/link checks stay local.
- [ ] Room schema/migration changes include regression coverage.
- [ ] Relevant living docs/ADR/PROGRESS entries are updated in this PR.
- [ ] No secrets, private notification text, backups, or personal test data were committed.
- [ ] `docs/threat-model.md` is updated if security boundaries changed.

## Device checks

<!-- List only checks CI cannot perform; write "None" when not needed. -->
