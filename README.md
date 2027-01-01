# Petu

<!-- External contributor workflow check. Close without merging. -->

Petu is a local-first Android app that combines a few personal tools in one native
Kotlin/Jetpack Compose application. Its mini-apps are Nutrition, Spends, and Period
tracking. Petu began as a way to estimate calories from meal photos. It grew to
include spending and period records so you can keep these personal records on your
device, choose when to use an online provider, and move your data with an encrypted
backup.

## Screenshots

| Home | On-device AI models | Backup |
| --- | --- | --- |
| <img src="app/src/main/res/drawable-nodpi/walkthrough_home.png" width="220" alt="Petu home with sample spending and nutrition" /> | <img src="app/src/main/res/drawable-nodpi/walkthrough_local_models.png" width="220" alt="Petu on-device AI model settings" /> | <img src="app/src/main/res/drawable-nodpi/walkthrough_backup.png" width="220" alt="Petu backup settings" /> |

## Install on Android

Petu requires Android 10 (API 29) or later. Install [Petu by Mr Perfectly Fine on Google Play](https://play.google.com/store/apps/details?id=com.mrperfectlyfine.petu)
or use the [latest stable GitHub release](https://github.com/krishna15898/Petu/releases/latest).
For GitHub, download `petu-release.apk`, `SHA256SUMS`, and `signed-build.json` from
the same tagged release page. GitHub currently requires repository access to
download them.

Before installing, put all three files in the same directory and run
`sha256sum -c SHA256SUMS` on Linux. On macOS, use `shasum -a 256 -c SHA256SUMS`. On Windows, use
`Get-FileHash -Algorithm SHA256 .\petu-release.apk` in PowerShell and compare the
result with the APK entry in `SHA256SUMS`. These checks confirm the download matches
the release's checksum. `signed-build.json` records its source and signing provenance.

Open the APK on your phone. If prompted, allow installation from the app you used
to open the file. Use the same distribution channel for updates. If Android rejects
an update because the signing identity differs, follow the [data transfer instructions](docs/super-app/02-data-and-backup.md#publication-identity-and-transfer)
before removing an existing installation.

## Architecture

Petu is one Android application with independent `:feature:*` modules behind a
small shell and shared `:core:*` infrastructure. Feature modules never depend on
each other; shared concerns such as AI, backup, security, design, DataStore, and the
mini-app contract live under `:core:*`.

Start with:

- [AGENTS.md](AGENTS.md) for repository working rules.
- [Architecture overview](docs/super-app/00-overview.md).
- [Architecture decisions](docs/super-app/adr/).

## Build and verification

Install JDK 17 and the Android SDK with [command-line tools](https://developer.android.com/studio#command-line-tools-only),
Platform-Tools, `platforms;android-37.2` and `build-tools;36.0.0`. Accept the SDK
licenses through `sdkmanager --licenses`. Use the Gradle 9.9.4 wrapper included in
this repository. If you use Android Studio, select Rabbit 2 Patch 3 (2026.2.2) or
a newer stable release that supports Android Gradle Plugin 9.5, and set its Gradle
JDK to JDK 17. See the [Android Studio and AGP compatibility table](https://developer.android.com/build/releases/about-agp).

From a checkout you can access, set `JAVA_HOME` to JDK 17 and put its `bin` directory
on `PATH`. Set `ANDROID_HOME` to your SDK or let Android Studio create
`local.properties` with `sdk.dir`. A plain build needs no provider credentials,
release signing material or Gradle cache encryption key. See the [local settings example](local.properties.example).

```sh
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

On Windows, run `gradlew.bat :app:assembleDebug` in place of `./gradlew`. For ADB,
start an emulator or connect an Android device with USB debugging enabled and make
sure Platform-Tools is on `PATH`. Debug builds use the base application ID and the
repository's shared development certificate. Use an emulator or a test device
without an official Petu installation.

See [CONTRIBUTING.md](CONTRIBUTING.md) for the change and configuration workflow,
[TESTING.md](TESTING.md) for the full verification gate, and the [threat model](docs/threat-model.md)
for security-review context. See [SUPPORT.md](SUPPORT.md) for ordinary support and
[SECURITY.md](SECURITY.md) for vulnerability reporting.

Run the complete retained unit gate, debug/androidTest compilation, minified release
assembly, JNI/navigation/version checks and lint locally before pushing a completed
batch. All test execution and lint stay local. Ready PR CI builds debug/release
APKs and checks packaged contracts, then retains the verified unsigned release APK
and its provenance as a required Actions artifact.

After the merge, the owner separately approves the exact main commit for release.
CI validates the saved candidate, signs it with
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

## Known limitations

- On-device AI needs a compatible model download, sufficient memory and available
  storage. Online AI requires a key for the selected provider and is subject to
  that provider's terms and charges.
- Spends can capture transactions from notifications with Android notification
  access. It has no SMS inbox access and cannot recover old notifications.
- Nearby sharing needs both devices on a reachable local network. Keep an encrypted
  export before changing installation identity or moving to a new device.

## Roadmap

Current priorities are making builds easier to reproduce, documenting backup and
data transfer more clearly, and broadening device compatibility testing. Track
planned work and share requests in [GitHub Issues](https://github.com/krishna15898/Petu/issues).

## Google Play

See [Google Play distribution](docs/super-app/PLAY-PUBLICATION.md) for Play bundle,
signing and track checks. The GitHub APK installation instructions above apply to
the GitHub release channel.

## License

The source license is in [LICENSE](LICENSE). You may refer to Petu by name
when describing compatibility or crediting the project. Use your own name and
logo for modified or independently distributed builds, and identify them as
unofficial. The Petu name and logo identify official builds.

Petu's project code is licensed under [Apache-2.0](LICENSE). Third-party
components and assets retain their own terms. See the [third-party notices](app/src/main/assets/legal/third_party_notices.txt)
for bundled notices and the upstream terms for separately downloaded models.
The optional LFM2.5 model has [its own license with commercial-use conditions](https://huggingface.co/litert-community/LFM2.5-1.2B-Thinking/blob/1b1e49ad9dccdededc9d03bc0fe3071d83595d75/LICENSE).
