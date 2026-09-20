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
Unknown domains are ignored by older apps; known domains reject payload versions
newer than the installed contributor supports rather than attempting a destructive
downgrade. Auto-backup is a debounced WorkManager job any contributor can request.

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


## Update (2026-09-20): hostile-input hardening

PR #99 treats an imported backup as untrusted external input rather than assuming it
came from Petu. The engine now:

- streams ZIP input instead of buffering the entire archive;
- rejects absolute, parent-traversal, duplicate and unexpected entry paths;
- caps entry count, envelope/legacy-JSON size, per-file size and total extracted size;
- canonicalizes staged paths before writing;
- validates the envelope format and every known domain version before invoking the
  first contributor;
- rejects duplicate contributor domains on export.

Feature contributors still own domain-specific validation/transactions (Finance, for
example, restores its related Room tables atomically and preserves sharing replay
tombstones).

PR #99 also wraps new user-held backups in an authenticated encrypted outer format:
`PETUENC1` + per-file salt + GCM nonce + AES-256-GCM ciphertext. The key is derived
from the user password with PBKDF2-HMAC-SHA256; the password is never written into
the file. Automatic backups keep their password in KeyVault so WorkManager can run
without prompting, but cross-device recovery still requires the user to know the
password. Historical plaintext ZIP/JSON backups remain readable for backward
compatibility.
