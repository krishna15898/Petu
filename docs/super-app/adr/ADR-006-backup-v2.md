# ADR-006: Backup v2 — Zip Envelope with Per-App Contributors

**Status:** Accepted (2026-07-05)

## Context

v1 backup is a single JSON (`AppBackup`) covering only meals, targets, and a model
id; it omits saved meals, images, and profile prefs, never validates its own
`backupVersion`, and its logic is duplicated across `ExportImportViewModel` and
`AutoBackupService`. It cannot represent multiple mini-apps, and the planned
applicationId rename (decision #6) requires a *complete* export/import round-trip —
including meal image files.

## Decision

`:core:backup` owns a single engine producing a **zip archive**: `backup.json`
(versioned envelope, one `domains.<appId>` block per mini-app + a `shell` block)
plus `files/<appId>/...` for binaries. Mini-apps implement `BackupContributor`
(`domain`, `version`, `export`, `import`) discovered through the mini-app registry;
write/read contexts let contributors add files. Legacy v1 JSON is detected and
synthesized into a v2 envelope on import, so historical backups keep working.
Unknown domains are preserved with a warning (forward compatibility). Auto-backup
becomes a debounced WorkManager job any contributor can request.

## Alternatives considered

- **Flat JSON v2 (no zip):** cannot carry images ⇒ fails the rename round-trip
  requirement; rejected.
- **SQLite file copy per DB:** simple but couples backups to exact schema versions
  and can't merge shell prefs or survive schema drift; rejected.
- **Cloud sync:** out of scope entirely; local-first stance (`03-shared-infra.md` §5).

## Consequences

- Every new mini-app is backup-covered by implementing one interface; the engine
  never changes.
- Per-domain versioning localizes migration logic to the owning feature.
- Backups get larger (images); acceptable for user-held files, and auto-backup
  stays on a user-chosen SAF folder.
- Fitbit tokens deliberately excluded (device-scoped secrets; re-auth on restore).
