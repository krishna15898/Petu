# Contributing to Petu

Set up a [credential-free debug build](README.md#build-and-verification), then read
[AGENTS.md](AGENTS.md) for the module, CI, documentation and PR rules. Use [GitHub
Issues](https://github.com/krishna15898/Petu/issues) for ordinary bugs and feature
requests. Follow [SECURITY.md](SECURITY.md) for vulnerabilities.

For code changes:

1. Branch from the latest `main`.
2. Keep feature logic inside its owning `:feature:*` module.
3. Before committing/pushing code, run `bash scripts/preflight.sh` (fast compile-only gate).
   To make this automatic for source/build changes, run `bash scripts/install-git-hooks.sh`
   once (requires Python 3); it installs a local pre-commit hook that invokes the
   same preflight. If a different hook already exists, the installer leaves it
   untouched; integrate `bash scripts/preflight.sh` into that hook yourself.
4. Pass the full local unit/helper, debug/androidTest compilation, release/R8,
   package and lint gates in [TESTING.md](TESTING.md) before a batched push.
   Preflight is early feedback, not a replacement for these checks. Ready PR CI
   builds APKs and checks packaged contracts only; all tests and lint stay local.
   After merge, the owner can approve the exact commit for release. The workflow
   signs and publishes the retained PR APK without rebuilding it. A PR labeled
   `release:skip` stays ineligible for publication.
5. Keep the PR's **Release notes** section concrete and user-facing; those bullets are
   published directly in the next semantic GitHub Release.
6. Update the relevant living docs in the same PR when behavior or architecture changes.
7. Call out any physical-device verification that CI cannot perform.

Do not include API keys, release keystores, personal notification contents, exported
backups, or other private user data in commits, fixtures, issues, or logs.

## Local configuration

Use `JAVA_HOME` and `ANDROID_HOME` for the JDK and SDK paths, or use `sdk.dir` in
[local.properties](local.properties.example) for the SDK. In Petu Codespaces,
use the setup script to initialize the SDK environment before running `scripts/codespaces-verify.sh`.
The Gradle version defaults are usable locally. `PETU_VERSION_NAME` and
`PETU_VERSION_CODE` override them in a controlled build. `GRADLE_ENCRYPTION_KEY`
is only for optional cross-run Gradle project-state caching. Production signing
and publishing have their own [release procedure](docs/super-app/SDLC.md#release-procedure).

Enter optional online AI keys through Settings in the app. If an older setup
wrote `FITBIT_CLIENT_ID`, `OPENAI_API_KEY` or `GEMINI_API_KEY` in the ignored
`local.properties`, remove those lines locally and keep `sdk.dir` and your other
settings. Never copy the values into a ticket or commit.

## Local previews and independent builds

Use the [Preview build](docs/super-app/SDLC.md#test-a-pull-request-on-your-phone)
to test alongside an official Petu installation. Preview and the official build
use different app IDs, link schemes, Nearby service identities, and automatic
backup filenames. Give development builds a dedicated test backup folder.

For an independently distributed build, choose your own app ID, signing key,
name and logo. Configure distinct links, Nearby Wi-Fi and Bluetooth identities,
and automatic backup filenames before distributing the build. Changing only the
app ID leaves those names shared with the official build. See
[`PetuInstallation`](core/common/src/main/java/com/mrperfectlyfine/petu/core/common/PetuInstallation.kt)
and the [app variant configuration](app/build.gradle.kts). Two builds with the
same automatic backup filename can overwrite each other's backups if both
have access to the same folder. Use your own credentials and registrations for
any optional integration you enable.
