# Petu

Petu is a local-first Android app that combines a few personal tools in one native
Kotlin/Jetpack Compose application. Its mini-apps are Nutrition, Spends, and Period
tracking. Todo, Notes, and Net Worth were removed from the application and build to reduce CI work; older backups can still restore retained domains.

Petu supports on-device inference with local models. See [data and privacy](#data-and-privacy)
for how local inference differs from optional network features.

## Architecture

Petu is one Android application with independent `:feature:*` modules behind a
small shell and shared `:core:*` infrastructure. Feature modules never depend on
each other; shared concerns such as AI, backup, security, design, DataStore, and the
mini-app contract live under `:core:*`.

Start with:

- `AGENTS.md` for repository working rules.
- `docs/super-app/00-overview.md` for the architecture.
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

After the owner merges to main, CI validates that saved candidate, signs it with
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

## Data and privacy

Petu is intentionally local-first. Each mini-app owns its own Room database, backup
participation is explicit through `BackupContributor`, and there is no general
Petu backend. Nearby shared expenses use the local Wi-Fi network and pinned
installation identities rather than user accounts.

Local models are downloaded before use. Local inference runs on the device.
Optional cloud AI, integrations, and nearby sharing can exchange data when used.
Backups can contain personal finance, nutrition, and cycle information. Treat backup
files as sensitive personal data.

Read the [app privacy notice](app/src/main/assets/legal/privacy.txt) for details.
The [open-source publication checklist](docs/OPEN-SOURCE-CHECKLIST.md) includes
offline and network-observation checks for verifying local inference.

## Distribution

Play submission preparation and artifact/signing checks are documented in
[Google Play distribution](docs/super-app/PLAY-PUBLICATION.md). GitHub APK delivery
and Play Store publication are separate steps.

The app targets Android API 36 with a minimum API of 29. Transaction capture uses
Android notification access; Petu does not request raw SMS history.

## License

Petu's project code is licensed under [Apache-2.0](LICENSE). Third-party
components and assets retain their own terms. See the [third-party notices](app/src/main/assets/legal/third_party_notices.txt)
for bundled notices and the upstream terms for separately downloaded models.
The optional LFM2.5 model has [its own license with commercial-use conditions](https://huggingface.co/litert-community/LFM2.5-1.2B-Thinking/blob/1b1e49ad9dccdededc9d03bc0fe3071d83595d75/LICENSE).
