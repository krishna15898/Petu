# Petu

Petu is a local-first Android app that combines a few personal tools in one native
Kotlin/Jetpack Compose application. Its mini-apps are Nutrition, Spends, and Period
tracking. Todo, Notes, and Net Worth were removed from the application and build to reduce CI work; older backups can still restore retained domains.

This is a private application repository. Publishing the app on Google Play does
not change access to its source code.

## Architecture

Petu is one Android application with independent `:feature:*` modules behind a
small shell and shared `:core:*` infrastructure. Feature modules never depend on
each other; shared concerns such as AI, backup, security, design, DataStore, and the
mini-app contract live under `:core:*`.

Start with:

- `AGENTS.md` for repository working rules.
- `docs/super-app/00-overview.md` for the architecture.
- [Notion project](https://app.notion.com/p/3f3c522b1f6881aeb585d5f404fbe6c9) for plans and delivery status.
- `docs/super-app/adr/` for durable architectural decisions.

## Build and verification

The repository uses Gradle convention plugins under `build-logic/` and a version
catalog under `gradle/libs.versions.toml`.

Commands and the minimal regression/phone-check matrix live in [TESTING.md](TESTING.md).
Security-review context lives in [docs/threat-model.md](docs/threat-model.md); set
that repository-relative path in Codex's security-review settings.

Run the complete retained unit gate, debug/androidTest compilation, minified release
assembly, JNI/navigation/version checks and lint locally before pushing a completed
batch. All test execution and lint stay local. Ready PR CI builds debug/release
APKs and checks packaged contracts, then retains the verified unsigned release APK
and its provenance as a required Actions artifact.

After an authorized merge to main, CI validates that saved candidate, signs it with
the existing production identity and publishes a signed GitHub Release. Main never
rebuilds the APK; missing, expired or stale candidates require an explicit refresh.
PR builds never receive production signing credentials. See the
[release procedure](docs/super-app/SDLC.md#release-procedure) for candidate retention,
public configuration and recovery. Merging and Play Store publication require separate
owner authorization.

Gradle configuration caching is enabled with strict compatibility checks. Its
verification tasks still validate current source and module dependencies. CI
version changes update both manifests and BuildConfig without rebuilding the
configuration model.

The owner's current choice is local/per-job configuration caching, with no secret
setup required. Optional cross-run project-state caching stays disabled unless a
separate `GRADLE_ENCRYPTION_KEY` is supplied. Its key and Gradle's default keystore
are excluded from cached data.

The replacement dependency-submission workflow runs on main dependency/build-input
changes or manual dispatch. It generates a fresh graph without compiling or testing.
The separate GitHub-managed automatic submission must be disabled after the
replacement is established; adding YAML alone does not change that setting.

## Data model

Petu is intentionally local-first. Each mini-app owns its own Room database, backup
participation is explicit through `BackupContributor`, and there is no general
Petu backend. Nearby shared expenses use the local Wi-Fi network and pinned
installation identities rather than user accounts.

Backups can contain personal finance, nutrition, and cycle information. Treat backup
files as sensitive personal data.

## Distribution

Play submission preparation and artifact/signing checks are documented in
[Google Play distribution](docs/super-app/PLAY-PUBLICATION.md). GitHub APK delivery
and Play Store publication are separate steps.

The app targets Android API 36 with a minimum API of 29. Transaction capture uses
Android notification access; Petu does not request raw SMS history.
