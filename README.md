# Petu

Petu is a local-first Android app that combines a few personal tools in one native
Kotlin/Jetpack Compose application. The currently surfaced mini-apps are Nutrition,
Spends, and Period tracking; Todo, Notes, and Net Worth remain registered in the
codebase so their existing data and backups are preserved while they are hidden from
the current Home experience.

## Architecture

Petu is one Android application with independent `:feature:*` modules behind a
small shell and shared `:core:*` infrastructure. Feature modules never depend on
each other; shared concerns such as AI, backup, security, design, DataStore, and the
mini-app contract live under `:core:*`.

Start with:

- `AGENTS.md` for repository working rules.
- `docs/super-app/00-overview.md` for the architecture.
- `docs/super-app/PROGRESS.md` for current state.
- `docs/super-app/adr/` for durable architectural decisions.

## Build and verification

The repository uses Gradle convention plugins under `build-logic/` and a version
catalog under `gradle/libs.versions.toml`.

```bash
./gradlew verify :app:assembleRelease
# Lint stays local, separate from CI:
bash scripts/lint.sh
```

GitHub Actions is the authoritative build oracle for agent-driven work because many
agent sandboxes do not have an Android SDK. PR CI also builds the unsigned release
candidate/R8 output that is promoted after merge when the verified Git tree is
identical to final `main`. Unit tests and APK/R8 builds run in parallel; the
required `verify-pr` check passes only when both jobs pass. Hosted CI does not run
lint, including release lintVital. Local `lintLocal` checks every Android module.

## Data model

Petu is intentionally local-first. Each mini-app owns its own Room database, backup
participation is explicit through `BackupContributor`, and there is no general
Petu backend. Nearby shared expenses use the local Wi-Fi network and pinned
installation identities rather than user accounts.

Backups can contain personal finance, nutrition, and cycle information. Treat backup
files as sensitive personal data.

## Distribution

The app targets Android API 36 with a minimum API of 29. Transaction capture uses
Android notification access; Petu does not request raw SMS history.
