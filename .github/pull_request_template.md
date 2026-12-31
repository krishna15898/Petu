## What changed

<!-- Short user-visible/architectural summary. -->

## Release notes

<!--
Write 3–8 brief, concrete user-facing bullets. Mention features added, bugs fixed,
and meaningful version/runtime upgrades. This section is published into the v*
GitHub Release. Avoid vague bullets like "misc fixes" or repeating only the PR title.
If useful, group bullets under ### Added / ### Fixed / ### Changed.
Keep the entire PR title and body safe for release publication: do not include
private user data, credentials, confidential security details or private links.
-->

## Release impact

Choose the semantic release impact from the PR title:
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

<!-- Replace this section heading with the output of python3 tools/review/cli.py verification. -->
- [ ] Ran the Petu specialist review (`tools/review/README.md`) on the current revision, addressed actionable findings and human feedback, and recorded review gaps.
- [ ] Before merge, verified the latest eligible Android CI candidate and its expiry, or explained why this PR does not target main.

- [ ] Complete retained unit tests, module/source guards and latest exact-source APK/R8/JNI/navigation/version checks passed locally.
- [ ] Affected checks from `TESTING.md` passed; lint/link checks stay local.
- [ ] Current debug APK was installed and affected flows exercised in a local Android emulator (or app-unaffected changes are marked N/A).
- [ ] UI changes include actual, comparable before/after screenshots below using synthetic data.
- [ ] Room schema/migration changes include regression coverage.
- [ ] Relevant contracts/instructions and Notion project chapters are updated.
- [ ] No secrets, private notification text, backups, or personal test data were committed.
- [ ] Imported or adapted source has documented upstream revision, license and required attribution (or N/A); see `docs/super-app/DEVELOPMENT.md`.
- [ ] `docs/threat-model.md` is updated if security boundaries changed.

## Device checks

<!-- List physical/live checks local verification cannot establish; write "None" when not needed. -->

## UI screenshots

<!--
Required for UI changes; write "Not applicable — no UI changes" otherwise.
Embed actual before/after captures at stable URLs; use the same synthetic records,
emulator/device and API, window size, font scale and theme. Include changed menus,
dialogs or keyboard states when relevant. Scroll before diagnosing hidden content;
match comparison scroll positions and include relevant scrolled states.
Upload screenshots directly using GitHub's PR editor and embed the uploaded images
here. Never commit screenshots or upload routine PR pictures to Notion. Do not
substitute an external gallery link. If the agent cannot upload directly, report
that limitation. Do not use signed expiring URLs. No real personal records or generated mockups. Add one short sentence naming the visible fix and the flow exercised.

| Before | After |
| --- | --- |
| <img src="BEFORE_URL" width="300" alt="Before: describe the issue"> | <img src="AFTER_URL" width="300" alt="After: describe the correction"> |
-->
